/*
 * Copyright 2026 FuzzyForge
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.fuzzyforge.katalog.service;

import io.fuzzyforge.katalog.configuration.KatalogConfiguration;
import io.fuzzyforge.katalog.lookup.CustomSourceDefinition;
import io.fuzzyforge.katalog.lookup.CustomSourceLoader;
import io.fuzzyforge.katalog.lookup.MediaLookupRouteBuilder;
import io.fuzzyforge.katalog.lookup.MediaParsers;
import io.fuzzyforge.katalog.lookup.MediaSearchQuery;
import io.fuzzyforge.katalog.model.Book;
import io.fuzzyforge.katalog.model.MediaType;
import io.fuzzyforge.katalog.model.SourceInfo;
import io.yupiik.fusion.framework.api.scope.ApplicationScoped;
import io.yupiik.fusion.framework.build.api.lifecycle.Destroy;
import io.yupiik.fusion.json.JsonMapper;
import org.apache.camel.CamelContext;
import org.apache.camel.ProducerTemplate;
import org.apache.camel.impl.DefaultCamelContext;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

@ApplicationScoped
public class BookLookupService {

    private static final Logger log = Logger.getLogger(BookLookupService.class.getName());
    private static final long SEARCH_CACHE_TTL_MS = 10 * 60 * 1000L;
    private static final int SEARCH_CACHE_MAX_SIZE = 100;

    private record CachedSearch(List<Book> results, long expiresAtMs) {}
    private record SourceCacheKey(String source, MediaSearchQuery query) {}

    private final CamelContext camelContext;
    private final ProducerTemplate producerTemplate;
    private final KatalogConfiguration config;
    private final List<CustomSourceDefinition> customSources;
    private final Map<MediaSearchQuery, CachedSearch> searchCache = new ConcurrentHashMap<>();
    private final Map<SourceCacheKey, CachedSearch> singleSourceCache = new ConcurrentHashMap<>();

    public BookLookupService(final JsonMapper jsonMapper, final KatalogConfiguration config) {
        this.config = config;
        if (config == null || jsonMapper == null) {
            // Proxy FusionSubclass : super(null, null) — ne pas démarrer Camel sur le proxy
            this.customSources = List.of();
            this.camelContext = null;
            this.producerTemplate = null;
            return;
        }
        this.customSources = CustomSourceLoader.load(config.customSourcesFile(), jsonMapper);
        this.camelContext = new DefaultCamelContext();
        try {
            this.camelContext.addRoutes(new MediaLookupRouteBuilder(config, jsonMapper, customSources));
            this.camelContext.start();
            this.producerTemplate = this.camelContext.createProducerTemplate();
        } catch (final Exception e) {
            throw new IllegalStateException("Impossible de démarrer le contexte Apache Camel de lookup", e);
        }
    }

    public List<SourceInfo> listActiveSources() {
        final var list = new java.util.ArrayList<SourceInfo>();
        list.add(new SourceInfo("bnf", "BnF SRU", "BOOK", false, true, true));
        list.add(new SourceInfo("itunes", "Apple Books / iTunes", "ALL", false, false, true));
        list.add(new SourceInfo("openlibrary", "Open Library", "BOOK", false, true, true));
        list.add(new SourceInfo("google-books", "Google Books", "BOOK", false, true, true));
        list.add(new SourceInfo("musicbrainz", "MusicBrainz", "MUSIC", false, true, true));
        if (config.discogsToken() != null && !config.discogsToken().isBlank()) {
            list.add(new SourceInfo("discogs", "Discogs", "MUSIC", false, true, false));
        }
        for (final var src : customSources) {
            list.add(new SourceInfo(
                    src.id(),
                    src.name(),
                    src.kind(),
                    true,
                    src.barcodeLookup() != null && src.barcodeLookup().isConfigured(),
                    src.search() != null && src.search().isConfigured()));
        }
        return List.copyOf(list);
    }

    public Optional<Book> lookupByIsbn(final String isbn) {
        return lookupByBarcode(isbn, null);
    }

    public Optional<Book> lookupByBarcode(final String barcode, final MediaType requestedType) {
        final var normalized = MediaParsers.normalizeBarcode(barcode);
        if (normalized.isBlank()) {
            return Optional.empty();
        }
        log.info("Camel lookup barcode=" + normalized + ", type=" + requestedType);
        final Map<String, Object> headers = new HashMap<>();
        if (requestedType != null) {
            headers.put(MediaLookupRouteBuilder.HEADER_MEDIA_TYPE, requestedType);
        }
        final Book result = producerTemplate.requestBodyAndHeaders(
                MediaLookupRouteBuilder.DIRECT_LOOKUP_BARCODE, normalized, headers, Book.class);
        return Optional.ofNullable(result);
    }

    @SuppressWarnings("unchecked")
    public List<Book> search(final MediaSearchQuery searchQuery) {
        if (searchQuery == null || searchQuery.isEmpty()) {
            return List.of();
        }
        final var key = searchQuery.normalized();
        final var now = System.currentTimeMillis();
        final var cached = searchCache.get(key);
        if (cached != null && cached.expiresAtMs() > now) {
            return cached.results();
        }
        log.info("Camel search q=" + key.query() + ", author=" + key.author()
                + ", year=" + key.year() + ", genre=" + key.genre() + ", lang=" + key.lang() + ", type=" + key.type());
        final var results = (List<Book>) producerTemplate.requestBody(
                MediaLookupRouteBuilder.DIRECT_SEARCH_MEDIA, key, List.class);
        final var safeResults = results != null ? results : List.<Book>of();
        if (!safeResults.isEmpty()) {
            if (searchCache.size() >= SEARCH_CACHE_MAX_SIZE) {
                searchCache.entrySet().removeIf(e -> e.getValue().expiresAtMs() <= now);
                if (searchCache.size() >= SEARCH_CACHE_MAX_SIZE) {
                    searchCache.clear();
                }
            }
            searchCache.put(key, new CachedSearch(safeResults, now + SEARCH_CACHE_TTL_MS));
        }
        return safeResults;
    }

    @SuppressWarnings("unchecked")
    public List<Book> searchSingleSource(final String sourceId, final MediaSearchQuery searchQuery) {
        if (sourceId == null || sourceId.isBlank() || searchQuery == null || searchQuery.isEmpty()) {
            return List.of();
        }
        final var normalizedSource = sourceId.trim().toLowerCase(java.util.Locale.ROOT);
        final var key = searchQuery.normalized();
        final var cacheKey = new SourceCacheKey(normalizedSource, key);
        final var now = System.currentTimeMillis();
        final var cached = singleSourceCache.get(cacheKey);
        if (cached != null && cached.expiresAtMs() > now) {
            return cached.results();
        }

        final String endpoint = switch (normalizedSource) {
            case "bnf" -> "direct:search-bnf";
            case "itunes" -> key.type() != null && key.type().isMusic()
                    ? "direct:search-itunes-music"
                    : "direct:search-itunes-books";
            case "itunes-music" -> "direct:search-itunes-music";
            case "google-books" -> "direct:search-google-books";
            case "openlibrary" -> "direct:search-openlibrary";
            case "musicbrainz" -> "direct:search-musicbrainz-only";
            default -> customSources.stream()
                    .anyMatch(s -> s.id().equalsIgnoreCase(normalizedSource)
                            && s.search() != null && s.search().isConfigured())
                    ? "direct:custom-search-" + normalizedSource
                    : null;
        };
        if (endpoint == null) {
            return List.of();
        }

        final var raw = (List<Book>) producerTemplate.requestBodyAndHeader(
                endpoint, null, MediaLookupRouteBuilder.HEADER_SEARCH_QUERY, key, List.class);
        final var filtered = MediaParsers.mergeSearchResults(
                raw != null ? raw : List.of(), List.of(), key.year(), key.clampedLimit());
        if (!filtered.isEmpty()) {
            if (singleSourceCache.size() >= SEARCH_CACHE_MAX_SIZE * 2) {
                singleSourceCache.entrySet().removeIf(e -> e.getValue().expiresAtMs() <= now);
                if (singleSourceCache.size() >= SEARCH_CACHE_MAX_SIZE * 2) {
                    singleSourceCache.clear();
                }
            }
            singleSourceCache.put(cacheKey, new CachedSearch(filtered, now + SEARCH_CACHE_TTL_MS));
        }
        return filtered;
    }

    @Destroy
    public void stop() {
        if (producerTemplate != null) {
            try {
                producerTemplate.stop();
            } catch (final Exception ignored) {
                // best effort
            }
        }
        if (camelContext != null) {
            try {
                camelContext.stop();
            } catch (final Exception ignored) {
                // best effort
            }
        }
    }
}
