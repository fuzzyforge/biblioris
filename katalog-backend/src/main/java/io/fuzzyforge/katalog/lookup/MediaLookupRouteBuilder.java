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

package io.fuzzyforge.katalog.lookup;

import io.fuzzyforge.katalog.configuration.KatalogConfiguration;
import io.fuzzyforge.katalog.model.Book;
import io.fuzzyforge.katalog.model.MediaType;
import io.yupiik.fusion.json.JsonMapper;
import org.apache.camel.Exchange;
import org.apache.camel.LoggingLevel;
import org.apache.camel.builder.RouteBuilder;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Routes Apache Camel d'enrichissement multi-sources par code-barres (ISBN / EAN / UPC) :
 * - Livres / BD / Comics : BnF SRU -> Open Library -> Google Books
 * - Musique (CD / Vinyles) : MusicBrainz (+ Cover Art Archive, avec throttle 1 req/s) -> Discogs (si token configuré)
 */
public class MediaLookupRouteBuilder extends RouteBuilder {

    public static final String DIRECT_LOOKUP_BARCODE = "direct:lookup-barcode";
    public static final String DIRECT_SEARCH_MEDIA = "direct:search-media";
    public static final String HEADER_BARCODE = "katalogBarcode";
    public static final String HEADER_MEDIA_TYPE = "katalogMediaType";
    public static final String HEADER_SEARCH_QUERY = "katalogSearchQuery";
    private static final String HEADER_TARGET_URL = "katalogTargetUrl";

    private static final String USER_AGENT = "Katalog/0.1 (https://github.com/fuzzyforge/katalog)";
    private static final String HTTP_OPTIONS = "throwExceptionOnFailure=false&connectTimeout=5000&responseTimeout=8000";
    private static final String SEARCH_HTTP_OPTIONS = "throwExceptionOnFailure=false&connectTimeout=2500&responseTimeout=3500";
    private static final long SEARCH_FUTURE_TIMEOUT_MS = 3500L;

    private final KatalogConfiguration config;
    private final JsonMapper jsonMapper;
    private final java.util.List<CustomSourceDefinition> customSources;
    private org.apache.camel.ProducerTemplate internalProducer;

    public MediaLookupRouteBuilder(final KatalogConfiguration config, final JsonMapper jsonMapper) {
        this(config, jsonMapper, java.util.List.of());
    }

    public MediaLookupRouteBuilder(final KatalogConfiguration config,
                                   final JsonMapper jsonMapper,
                                   final java.util.List<CustomSourceDefinition> customSources) {
        this.config = config;
        this.jsonMapper = jsonMapper;
        this.customSources = customSources != null ? java.util.List.copyOf(customSources) : java.util.List.of();
    }

    @Override
    public void configure() {
        this.internalProducer = getContext().createProducerTemplate();

        onException(Exception.class)
                .handled(true)
                .log(LoggingLevel.WARN, "Lookup/search source error: ${exception.message}")
                .setBody(constant((Object) null));

        from(DIRECT_LOOKUP_BARCODE)
                .routeId("katalog-lookup-barcode")
                .process(exchange -> {
                    final var normalized = MediaParsers.normalizeBarcode(exchange.getIn().getBody(String.class));
                    exchange.getIn().setHeader(HEADER_BARCODE, normalized);
                    exchange.getIn().setBody(null);
                })
                .choice()
                    .when(exchange -> {
                        final var requested = exchange.getIn().getHeader(HEADER_MEDIA_TYPE, MediaType.class);
                        if (requested != null) {
                            return requested.isMusic();
                        }
                        final var barcode = exchange.getIn().getHeader(HEADER_BARCODE, String.class);
                        return !MediaParsers.isIsbn(barcode);
                    })
                        .to("direct:lookup-music")
                    .otherwise()
                        .to("direct:lookup-book")
                .end();

        final var bookRoute = from("direct:lookup-book").routeId("katalog-lookup-book");
        for (final var src : customSources) {
            if (src.isBeforeBuiltin() && src.supportsBook() && src.barcodeLookup() != null && src.barcodeLookup().isConfigured()) {
                bookRoute.choice().when(body().isNull()).to("direct:custom-lookup-" + src.id()).end();
            }
        }
        bookRoute
                .choice().when(body().isNull()).to("direct:lookup-bnf").end()
                .choice().when(body().isNull()).to("direct:lookup-openlibrary").end()
                .choice().when(body().isNull()).to("direct:lookup-google-books").end();
        for (final var src : customSources) {
            if (!src.isBeforeBuiltin() && src.supportsBook() && src.barcodeLookup() != null && src.barcodeLookup().isConfigured()) {
                bookRoute.choice().when(body().isNull()).to("direct:custom-lookup-" + src.id()).end();
            }
        }

        final var musicRoute = from("direct:lookup-music").routeId("katalog-lookup-music");
        for (final var src : customSources) {
            if (src.isBeforeBuiltin() && src.supportsMusic() && src.barcodeLookup() != null && src.barcodeLookup().isConfigured()) {
                musicRoute.choice().when(body().isNull()).to("direct:custom-lookup-" + src.id()).end();
            }
        }
        musicRoute
                .choice().when(body().isNull()).to("direct:lookup-musicbrainz").end()
                .choice()
                    .when(exchange -> exchange.getIn().getBody(Book.class) == null
                            && config.discogsToken() != null && !config.discogsToken().isBlank())
                        .to("direct:lookup-discogs")
                .end();
        for (final var src : customSources) {
            if (!src.isBeforeBuiltin() && src.supportsMusic() && src.barcodeLookup() != null && src.barcodeLookup().isConfigured()) {
                musicRoute.choice().when(body().isNull()).to("direct:custom-lookup-" + src.id()).end();
            }
        }

        from("direct:lookup-bnf")
                .routeId("katalog-lookup-bnf")
                .process(exchange -> {
                    final var barcode = exchange.getIn().getHeader(HEADER_BARCODE, String.class);
                    final var query = URLEncoder.encode("bib.isbn all \"" + barcode + "\"", StandardCharsets.UTF_8);
                    final var url = stripTrailingSlash(config.bnfSruBaseUrl())
                            + "/api/SRU?version=1.2&operation=searchRetrieve&recordSchema=dublincore&maximumRecords=1&query="
                            + query + "&" + HTTP_OPTIONS;
                    exchange.getIn().setHeader(HEADER_TARGET_URL, url);
                    exchange.getIn().setHeader(Exchange.HTTP_METHOD, "GET");
                    exchange.getIn().setHeader("User-Agent", USER_AGENT);
                })
                .toD("${header.katalogTargetUrl}")
                .process(exchange -> {
                    final var status = exchange.getIn().getHeader(Exchange.HTTP_RESPONSE_CODE, Integer.class);
                    if (status == null || status != 200) {
                        exchange.getIn().setBody(null);
                        return;
                    }
                    final var xml = exchange.getIn().getBody(String.class);
                    final var barcode = exchange.getIn().getHeader(HEADER_BARCODE, String.class);
                    final var requested = exchange.getIn().getHeader(HEADER_MEDIA_TYPE, MediaType.class);
                    exchange.getIn().setBody(MediaParsers.parseBnfSru(barcode, xml, requested, config.bnfSruBaseUrl()));
                });

        from("direct:lookup-openlibrary")
                .routeId("katalog-lookup-openlibrary")
                .process(exchange -> {
                    final var barcode = exchange.getIn().getHeader(HEADER_BARCODE, String.class);
                    final var url = stripTrailingSlash(config.openLibraryBaseUrl())
                            + "/api/books?bibkeys=ISBN:" + barcode + "&format=json&jscmd=data&" + HTTP_OPTIONS;
                    exchange.getIn().setHeader(HEADER_TARGET_URL, url);
                    exchange.getIn().setHeader(Exchange.HTTP_METHOD, "GET");
                    exchange.getIn().setHeader("User-Agent", USER_AGENT);
                })
                .toD("${header.katalogTargetUrl}")
                .process(exchange -> {
                    final var status = exchange.getIn().getHeader(Exchange.HTTP_RESPONSE_CODE, Integer.class);
                    if (status == null || status != 200) {
                        exchange.getIn().setBody(null);
                        return;
                    }
                    final var json = exchange.getIn().getBody(String.class);
                    final var barcode = exchange.getIn().getHeader(HEADER_BARCODE, String.class);
                    final var requested = exchange.getIn().getHeader(HEADER_MEDIA_TYPE, MediaType.class);
                    exchange.getIn().setBody(MediaParsers.parseOpenLibrary(barcode, json, requested, jsonMapper));
                });

        from("direct:lookup-google-books")
                .routeId("katalog-lookup-google-books")
                .process(exchange -> {
                    final var barcode = exchange.getIn().getHeader(HEADER_BARCODE, String.class);
                    final var apiKey = config.googleBooksApiKey() != null && !config.googleBooksApiKey().isBlank()
                            ? "&key=" + config.googleBooksApiKey()
                            : "";
                    final var url = stripTrailingSlash(config.googleBooksBaseUrl())
                            + "/books/v1/volumes?q=isbn:" + barcode + apiKey + "&" + HTTP_OPTIONS;
                    exchange.getIn().setHeader(HEADER_TARGET_URL, url);
                    exchange.getIn().setHeader(Exchange.HTTP_METHOD, "GET");
                    exchange.getIn().setHeader("User-Agent", USER_AGENT);
                })
                .toD("${header.katalogTargetUrl}")
                .process(exchange -> {
                    final var status = exchange.getIn().getHeader(Exchange.HTTP_RESPONSE_CODE, Integer.class);
                    if (status == null || status != 200) {
                        exchange.getIn().setBody(null);
                        return;
                    }
                    final var json = exchange.getIn().getBody(String.class);
                    final var barcode = exchange.getIn().getHeader(HEADER_BARCODE, String.class);
                    final var requested = exchange.getIn().getHeader(HEADER_MEDIA_TYPE, MediaType.class);
                    exchange.getIn().setBody(MediaParsers.parseGoogleBooks(barcode, json, requested, jsonMapper));
                });

        from("direct:lookup-musicbrainz")
                .routeId("katalog-lookup-musicbrainz")
                .throttle(1).timePeriodMillis(1000)
                .process(exchange -> {
                    final var barcode = exchange.getIn().getHeader(HEADER_BARCODE, String.class);
                    final var rawQuery = barcode.length() == 13 && barcode.startsWith("0")
                            ? "barcode:" + barcode + " OR barcode:" + barcode.substring(1)
                            : "barcode:" + barcode;
                    final var encodedQuery = URLEncoder.encode(rawQuery, StandardCharsets.UTF_8);
                    final var url = stripTrailingSlash(config.musicBrainzBaseUrl())
                            + "/ws/2/release/?query=" + encodedQuery + "&fmt=json&limit=1&" + HTTP_OPTIONS;
                    exchange.getIn().setHeader(HEADER_TARGET_URL, url);
                    exchange.getIn().setHeader(Exchange.HTTP_METHOD, "GET");
                    exchange.getIn().setHeader("User-Agent", USER_AGENT);
                    exchange.getIn().setHeader("Accept", "application/json");
                })
                .toD("${header.katalogTargetUrl}")
                .process(exchange -> {
                    final var status = exchange.getIn().getHeader(Exchange.HTTP_RESPONSE_CODE, Integer.class);
                    if (status == null || status != 200) {
                        exchange.getIn().setBody(null);
                        return;
                    }
                    final var json = exchange.getIn().getBody(String.class);
                    final var barcode = exchange.getIn().getHeader(HEADER_BARCODE, String.class);
                    final var requested = exchange.getIn().getHeader(HEADER_MEDIA_TYPE, MediaType.class);
                    exchange.getIn().setBody(MediaParsers.parseMusicBrainz(
                            barcode, json, requested, config.coverArtArchiveBaseUrl(), jsonMapper));
                });

        from("direct:lookup-discogs")
                .routeId("katalog-lookup-discogs")
                .process(exchange -> {
                    final var barcode = exchange.getIn().getHeader(HEADER_BARCODE, String.class);
                    final var url = stripTrailingSlash(config.discogsBaseUrl())
                            + "/database/search?barcode=" + barcode + "&type=release&per_page=1&" + HTTP_OPTIONS;
                    exchange.getIn().setHeader(HEADER_TARGET_URL, url);
                    exchange.getIn().setHeader(Exchange.HTTP_METHOD, "GET");
                    exchange.getIn().setHeader("User-Agent", USER_AGENT);
                    exchange.getIn().setHeader("Authorization", "Discogs token=" + config.discogsToken());
                })
                .toD("${header.katalogTargetUrl}")
                .process(exchange -> {
                    final var status = exchange.getIn().getHeader(Exchange.HTTP_RESPONSE_CODE, Integer.class);
                    if (status == null || status != 200) {
                        exchange.getIn().setBody(null);
                        return;
                    }
                    final var json = exchange.getIn().getBody(String.class);
                    final var barcode = exchange.getIn().getHeader(HEADER_BARCODE, String.class);
                    final var requested = exchange.getIn().getHeader(HEADER_MEDIA_TYPE, MediaType.class);
                    exchange.getIn().setBody(MediaParsers.parseDiscogs(barcode, json, requested, jsonMapper));
                });

        // === Recherche multi-critères (titre, auteur, année, genre, langue, type) ===
        from(DIRECT_SEARCH_MEDIA)
                .routeId("katalog-search-media")
                .process(exchange -> {
                    final var raw = exchange.getIn().getBody(MediaSearchQuery.class);
                    exchange.getIn().setHeader(HEADER_SEARCH_QUERY, raw != null ? raw.normalized() : null);
                })
                .choice()
                    .when(exchange -> {
                        final var q = exchange.getIn().getHeader(HEADER_SEARCH_QUERY, MediaSearchQuery.class);
                        return q != null && q.type() != null && q.type().isMusic();
                    })
                        .to("direct:search-musicbrainz")
                    .otherwise()
                        .to("direct:search-books-aggregated")
                .end();

        from("direct:search-books-aggregated")
                .routeId("katalog-search-books-aggregated")
                .process(exchange -> {
                    final var q = exchange.getIn().getHeader(HEADER_SEARCH_QUERY, MediaSearchQuery.class);
                    final var bnfFuture = callSearchAsync("direct:search-bnf", q);
                    final var itunesFuture = callSearchAsync("direct:search-itunes-books", q);
                    final var googleFuture = callSearchAsync("direct:search-google-books", q);
                    final var olFuture = callSearchAsync("direct:search-openlibrary", q);

                    final var customFutures = new java.util.LinkedHashMap<CustomSourceDefinition, java.util.concurrent.CompletableFuture<java.util.List<Book>>>();
                    for (final var src : customSources) {
                        if (src.supportsBook() && src.search() != null && src.search().isConfigured()) {
                            customFutures.put(src, callSearchAsync("direct:custom-search-" + src.id(), q));
                        }
                    }

                    final var musicFuture = q.type() == null
                            ? callSearchAsync("direct:search-musicbrainz",
                                    new MediaSearchQuery(q.query(), q.author(), q.year(), q.genre(), null, q.lang(), 4))
                            : null;

                    final var bnfResults = bnfFuture.join();
                    final var itunesResults = itunesFuture.join();
                    final var googleResults = googleFuture.join();
                    final var olResults = olFuture.join();

                    // Quand lang=fr : BnF (100% éditions FR) + Google Books + Open Library en priorité, puis Apple Books en complément.
                    // Sinon : Apple Books (couvertures HD + résumés) + BnF + Google Books + Open Library.
                    var merged = "fr".equals(q.normalizedLang())
                            ? MediaParsers.mergeSearchResults(bnfResults, googleResults, q.year(), q.clampedLimit())
                            : MediaParsers.mergeSearchResults(itunesResults, bnfResults, q.year(), q.clampedLimit());
                    merged = "fr".equals(q.normalizedLang())
                            ? MediaParsers.mergeSearchResults(merged, olResults, q.year(), q.clampedLimit())
                            : MediaParsers.mergeSearchResults(merged, googleResults, q.year(), q.clampedLimit());
                    merged = "fr".equals(q.normalizedLang())
                            ? MediaParsers.mergeSearchResults(merged, itunesResults, q.year(), q.clampedLimit())
                            : MediaParsers.mergeSearchResults(merged, olResults, q.year(), q.clampedLimit());

                    for (final var entry : customFutures.entrySet()) {
                        final var customRes = entry.getValue().join();
                        if (!customRes.isEmpty()) {
                            merged = entry.getKey().isBeforeBuiltin()
                                    ? MediaParsers.mergeSearchResults(customRes, merged, q.year(), q.clampedLimit())
                                    : MediaParsers.mergeSearchResults(merged, customRes, q.year(), q.clampedLimit());
                        }
                    }
                    if (musicFuture != null && merged.size() < q.clampedLimit()) {
                        final var musicResults = musicFuture.join();
                        if (!musicResults.isEmpty()) {
                            merged = MediaParsers.mergeSearchResults(merged, musicResults, q.year(), q.clampedLimit());
                        }
                    }
                    exchange.getIn().setBody(merged);
                });

        from("direct:search-bnf")
                .routeId("katalog-search-bnf")
                .process(exchange -> {
                    final var q = exchange.getIn().getHeader(HEADER_SEARCH_QUERY, MediaSearchQuery.class);
                    final var clauses = new java.util.ArrayList<String>();
                    if (q.query() != null && !q.query().isBlank()) {
                        clauses.add("bib.title all \"" + q.query().replace("\"", "") + "\"");
                    }
                    if (q.author() != null && !q.author().isBlank()) {
                        clauses.add("bib.author all \"" + q.author().replace("\"", "") + "\"");
                    }
                    if (q.genre() != null && !q.genre().isBlank()) {
                        clauses.add("bib.subject all \"" + q.genre().replace("\"", "") + "\"");
                    }
                    if (q.year() != null) {
                        clauses.add("bib.publicationdate all \"" + q.year() + "\"");
                    }
                    if (q.normalizedLang() != null) {
                        final var iso3 = toOpenLibraryLang(q.normalizedLang());
                        if (iso3 != null) {
                            clauses.add("bib.language all \"" + iso3 + "\"");
                        }
                    }
                    final var cql = URLEncoder.encode(String.join(" and ", clauses), StandardCharsets.UTF_8);
                    final var url = stripTrailingSlash(config.bnfSruBaseUrl())
                            + "/api/SRU?version=1.2&operation=searchRetrieve&recordSchema=dublincore&maximumRecords="
                            + Math.min(q.clampedLimit(), 10) + "&query=" + cql + "&" + SEARCH_HTTP_OPTIONS;
                    exchange.getIn().setHeader(HEADER_TARGET_URL, url);
                    exchange.getIn().setHeader(Exchange.HTTP_METHOD, "GET");
                    exchange.getIn().setHeader("User-Agent", USER_AGENT);
                })
                .toD("${header.katalogTargetUrl}")
                .process(exchange -> {
                    final var status = exchange.getIn().getHeader(Exchange.HTTP_RESPONSE_CODE, Integer.class);
                    final var q = exchange.getIn().getHeader(HEADER_SEARCH_QUERY, MediaSearchQuery.class);
                    if (status == null || status != 200) {
                        exchange.getIn().setBody(java.util.List.of());
                        return;
                    }
                    final var xml = exchange.getIn().getBody(String.class);
                    exchange.getIn().setBody(MediaParsers.parseBnfSruSearch(xml, q.type(), config.bnfSruBaseUrl()));
                });

        from("direct:search-itunes-books")
                .routeId("katalog-search-itunes-books")
                .process(exchange -> {
                    final var q = exchange.getIn().getHeader(HEADER_SEARCH_QUERY, MediaSearchQuery.class);
                    final var termParts = new java.util.ArrayList<String>();
                    if (q.query() != null && !q.query().isBlank()) termParts.add(q.query());
                    if (q.author() != null && !q.author().isBlank()) termParts.add(q.author());
                    if (q.genre() != null && !q.genre().isBlank()) termParts.add(q.genre());
                    if (termParts.isEmpty() && q.year() != null) termParts.add(String.valueOf(q.year()));
                    final var country = toItunesCountry(q.normalizedLang());
                    final var itunesLang = q.normalizedLang() != null ? "&lang=" + toItunesLang(q.normalizedLang()) : "";
                    final var url = stripTrailingSlash(config.itunesBaseUrl())
                            + "/search?term=" + URLEncoder.encode(String.join(" ", termParts), StandardCharsets.UTF_8)
                            + "&media=ebook&country=" + country + itunesLang + "&limit=" + q.clampedLimit() + "&" + SEARCH_HTTP_OPTIONS;
                    exchange.getIn().setHeader(HEADER_TARGET_URL, url);
                    exchange.getIn().setHeader(Exchange.HTTP_METHOD, "GET");
                    exchange.getIn().setHeader("User-Agent", USER_AGENT);
                })
                .toD("${header.katalogTargetUrl}")
                .process(exchange -> {
                    final var status = exchange.getIn().getHeader(Exchange.HTTP_RESPONSE_CODE, Integer.class);
                    final var q = exchange.getIn().getHeader(HEADER_SEARCH_QUERY, MediaSearchQuery.class);
                    if (status == null || status != 200) {
                        exchange.getIn().setBody(java.util.List.of());
                        return;
                    }
                    final var json = exchange.getIn().getBody(String.class);
                    exchange.getIn().setBody(MediaParsers.parseItunesSearch(json, q.type(), false, q.normalizedLang(), jsonMapper));
                });

        from("direct:search-itunes-music")
                .routeId("katalog-search-itunes-music")
                .process(exchange -> {
                    final var q = exchange.getIn().getHeader(HEADER_SEARCH_QUERY, MediaSearchQuery.class);
                    final var termParts = new java.util.ArrayList<String>();
                    if (q.query() != null && !q.query().isBlank()) termParts.add(q.query());
                    if (q.author() != null && !q.author().isBlank()) termParts.add(q.author());
                    if (q.genre() != null && !q.genre().isBlank()) termParts.add(q.genre());
                    if (termParts.isEmpty() && q.year() != null) termParts.add(String.valueOf(q.year()));
                    final var country = toItunesCountry(q.normalizedLang());
                    final var url = stripTrailingSlash(config.itunesBaseUrl())
                            + "/search?term=" + URLEncoder.encode(String.join(" ", termParts), StandardCharsets.UTF_8)
                            + "&media=music&entity=album&country=" + country + "&limit=" + q.clampedLimit() + "&" + SEARCH_HTTP_OPTIONS;
                    exchange.getIn().setHeader(HEADER_TARGET_URL, url);
                    exchange.getIn().setHeader(Exchange.HTTP_METHOD, "GET");
                    exchange.getIn().setHeader("User-Agent", USER_AGENT);
                })
                .toD("${header.katalogTargetUrl}")
                .process(exchange -> {
                    final var status = exchange.getIn().getHeader(Exchange.HTTP_RESPONSE_CODE, Integer.class);
                    final var q = exchange.getIn().getHeader(HEADER_SEARCH_QUERY, MediaSearchQuery.class);
                    if (status == null || status != 200) {
                        exchange.getIn().setBody(java.util.List.of());
                        return;
                    }
                    final var json = exchange.getIn().getBody(String.class);
                    exchange.getIn().setBody(MediaParsers.parseItunesSearch(json, q.type(), true, jsonMapper));
                });

        from("direct:search-google-books")
                .routeId("katalog-search-google-books")
                .process(exchange -> {
                    final var q = exchange.getIn().getHeader(HEADER_SEARCH_QUERY, MediaSearchQuery.class);
                    final var parts = new java.util.ArrayList<String>();
                    if (q.query() != null && !q.query().isBlank()) {
                        parts.add(q.query().trim());
                    }
                    if (q.author() != null && !q.author().isBlank()) {
                        parts.add("inauthor:" + q.author().trim());
                    }
                    if (q.genre() != null && !q.genre().isBlank()) {
                        parts.add("subject:" + q.genre().trim());
                    } else if (q.type() == MediaType.COMICS) {
                        parts.add("subject:comics");
                    } else if (q.type() == MediaType.BD) {
                        parts.add("subject:\"bande dessinee\"");
                    }
                    if (parts.isEmpty() && q.year() != null) {
                        parts.add(String.valueOf(q.year()));
                    }
                    final var encoded = URLEncoder.encode(String.join(" ", parts), StandardCharsets.UTF_8);
                    final var apiKey = config.googleBooksApiKey() != null && !config.googleBooksApiKey().isBlank()
                            ? "&key=" + config.googleBooksApiKey()
                            : "";
                    final var langParam = q.normalizedLang() != null ? "&langRestrict=" + q.normalizedLang() : "";
                    final var url = stripTrailingSlash(config.googleBooksBaseUrl())
                            + "/books/v1/volumes?q=" + encoded + "&maxResults=" + q.clampedLimit() + langParam + apiKey + "&" + SEARCH_HTTP_OPTIONS;
                    exchange.getIn().setHeader(HEADER_TARGET_URL, url);
                    exchange.getIn().setHeader(Exchange.HTTP_METHOD, "GET");
                    exchange.getIn().setHeader("User-Agent", USER_AGENT);
                })
                .toD("${header.katalogTargetUrl}")
                .process(exchange -> {
                    final var status = exchange.getIn().getHeader(Exchange.HTTP_RESPONSE_CODE, Integer.class);
                    final var q = exchange.getIn().getHeader(HEADER_SEARCH_QUERY, MediaSearchQuery.class);
                    if (status == null || status != 200) {
                        exchange.getIn().setBody(java.util.List.of());
                        return;
                    }
                    final var json = exchange.getIn().getBody(String.class);
                    exchange.getIn().setBody(MediaParsers.parseGoogleBooksSearch(json, q.type(), jsonMapper));
                });

        from("direct:search-openlibrary")
                .routeId("katalog-search-openlibrary")
                .process(exchange -> {
                    final var q = exchange.getIn().getHeader(HEADER_SEARCH_QUERY, MediaSearchQuery.class);
                    final var params = new java.util.ArrayList<String>();
                    if (q.query() != null && !q.query().isBlank()) {
                        params.add("q=" + URLEncoder.encode(q.query().trim(), StandardCharsets.UTF_8));
                    }
                    if (q.author() != null && !q.author().isBlank()) {
                        params.add("author=" + URLEncoder.encode(q.author().trim(), StandardCharsets.UTF_8));
                    }
                    if (q.genre() != null && !q.genre().isBlank()) {
                        params.add("subject=" + URLEncoder.encode(q.genre().trim(), StandardCharsets.UTF_8));
                    } else if (q.type() == MediaType.COMICS) {
                        params.add("subject=comics");
                    } else if (q.type() == MediaType.BD) {
                        params.add("subject=" + URLEncoder.encode("bande dessinée", StandardCharsets.UTF_8));
                    }
                    if (q.year() != null) {
                        params.add("first_publish_year=" + q.year());
                    }
                    if (q.normalizedLang() != null) {
                        final var iso2 = q.normalizedLang();
                        final var iso3 = toOpenLibraryLang(iso2);
                        if (iso3 != null) {
                            params.add("language=" + iso3);
                        }
                        params.add("lang=" + iso2);
                    }
                    params.add("limit=" + q.clampedLimit());
                    params.add("fields=key,title,author_name,publisher,first_publish_year,cover_i,isbn,subject,first_sentence");
                    final var url = stripTrailingSlash(config.openLibraryBaseUrl())
                            + "/search.json?" + String.join("&", params) + "&" + SEARCH_HTTP_OPTIONS;
                    exchange.getIn().setHeader(HEADER_TARGET_URL, url);
                    exchange.getIn().setHeader(Exchange.HTTP_METHOD, "GET");
                    exchange.getIn().setHeader("User-Agent", USER_AGENT);
                })
                .toD("${header.katalogTargetUrl}")
                .process(exchange -> {
                    final var status = exchange.getIn().getHeader(Exchange.HTTP_RESPONSE_CODE, Integer.class);
                    final var q = exchange.getIn().getHeader(HEADER_SEARCH_QUERY, MediaSearchQuery.class);
                    if (status == null || status != 200) {
                        exchange.getIn().setBody(java.util.List.of());
                        return;
                    }
                    final var json = exchange.getIn().getBody(String.class);
                    exchange.getIn().setBody(MediaParsers.parseOpenLibrarySearch(json, q.type(), jsonMapper));
                });

        from("direct:search-musicbrainz-only")
                .routeId("katalog-search-musicbrainz-only")
                .throttle(1).timePeriodMillis(1000)
                .process(exchange -> {
                    final var q = exchange.getIn().getHeader(HEADER_SEARCH_QUERY, MediaSearchQuery.class);
                    final var parts = new java.util.ArrayList<String>();
                    if (q.query() != null && !q.query().isBlank()) {
                        parts.add("release:\"" + q.query().trim().replace("\"", "") + "\"");
                    }
                    if (q.author() != null && !q.author().isBlank()) {
                        parts.add("artist:\"" + q.author().trim().replace("\"", "") + "\"");
                    }
                    if (q.genre() != null && !q.genre().isBlank()) {
                        parts.add("tag:\"" + q.genre().trim().replace("\"", "") + "\"");
                    }
                    if (q.year() != null) {
                        parts.add("date:" + q.year() + "*");
                    }
                    final var encoded = URLEncoder.encode(String.join(" AND ", parts), StandardCharsets.UTF_8);
                    final var url = stripTrailingSlash(config.musicBrainzBaseUrl())
                            + "/ws/2/release/?query=" + encoded + "&fmt=json&limit=" + q.clampedLimit() + "&" + SEARCH_HTTP_OPTIONS;
                    exchange.getIn().setHeader(HEADER_TARGET_URL, url);
                    exchange.getIn().setHeader(Exchange.HTTP_METHOD, "GET");
                    exchange.getIn().setHeader("User-Agent", USER_AGENT);
                    exchange.getIn().setHeader("Accept", "application/json");
                })
                .toD("${header.katalogTargetUrl}")
                .process(exchange -> {
                    final var status = exchange.getIn().getHeader(Exchange.HTTP_RESPONSE_CODE, Integer.class);
                    final var q = exchange.getIn().getHeader(HEADER_SEARCH_QUERY, MediaSearchQuery.class);
                    if (status == null || status != 200) {
                        exchange.getIn().setBody(java.util.List.of());
                        return;
                    }
                    final var json = exchange.getIn().getBody(String.class);
                    exchange.getIn().setBody(MediaParsers.parseMusicBrainzSearch(
                            json, q.type(), config.coverArtArchiveBaseUrl(), jsonMapper));
                });

        from("direct:search-musicbrainz")
                .routeId("katalog-search-musicbrainz")
                .process(exchange -> {
                    final var q = exchange.getIn().getHeader(HEADER_SEARCH_QUERY, MediaSearchQuery.class);
                    final var mbFuture = callSearchAsync("direct:search-musicbrainz-only", q);
                    final var itunesFuture = callSearchAsync("direct:search-itunes-music", q);
                    final var customFutures = new java.util.LinkedHashMap<CustomSourceDefinition, java.util.concurrent.CompletableFuture<java.util.List<Book>>>();
                    for (final var src : customSources) {
                        if (src.supportsMusic() && src.search() != null && src.search().isConfigured()) {
                            customFutures.put(src, callSearchAsync("direct:custom-search-" + src.id(), q));
                        }
                    }
                    var merged = MediaParsers.mergeSearchResults(
                            mbFuture.join(), itunesFuture.join(), q.year(), q.clampedLimit());
                    for (final var entry : customFutures.entrySet()) {
                        final var customRes = entry.getValue().join();
                        if (!customRes.isEmpty()) {
                            merged = entry.getKey().isBeforeBuiltin()
                                    ? MediaParsers.mergeSearchResults(customRes, merged, q.year(), q.clampedLimit())
                                    : MediaParsers.mergeSearchResults(merged, customRes, q.year(), q.clampedLimit());
                        }
                    }
                    exchange.getIn().setBody(merged);
                });

        // === Routes Camel générées dynamiquement pour les sources custom (sources.json) ===
        for (final var src : customSources) {
            if (src.barcodeLookup() != null && src.barcodeLookup().isConfigured()) {
                final var lookupSpec = src.barcodeLookup();
                org.apache.camel.model.ProcessorDefinition<?> route = from("direct:custom-lookup-" + src.id())
                        .routeId("katalog-custom-lookup-" + src.id());
                if (src.rateLimitPerSecond() > 0) {
                    route = route.throttle(src.rateLimitPerSecond()).timePeriodMillis(1000);
                }
                route.process(exchange -> {
                            final var barcode = exchange.getIn().getHeader(HEADER_BARCODE, String.class);
                            final var resolvedUrl = JsonPathExtractor.interpolateEnv(lookupSpec.url())
                                    .replace("{barcode}", URLEncoder.encode(barcode != null ? barcode : "", StandardCharsets.UTF_8));
                            final var sep = resolvedUrl.contains("?") ? "&" : "?";
                            exchange.getIn().setHeader(HEADER_TARGET_URL, resolvedUrl + sep + HTTP_OPTIONS);
                            exchange.getIn().setHeader(Exchange.HTTP_METHOD, "GET");
                            exchange.getIn().setHeader("User-Agent", USER_AGENT);
                            src.headers().forEach((k, v) ->
                                    exchange.getIn().setHeader(k, JsonPathExtractor.interpolateEnv(v)));
                        })
                        .toD("${header.katalogTargetUrl}")
                        .process(exchange -> {
                            final var status = exchange.getIn().getHeader(Exchange.HTTP_RESPONSE_CODE, Integer.class);
                            if (status == null || status != 200) {
                                exchange.getIn().setBody(null);
                                return;
                            }
                            final var json = exchange.getIn().getBody(String.class);
                            final var barcode = exchange.getIn().getHeader(HEADER_BARCODE, String.class);
                            final var requested = exchange.getIn().getHeader(HEADER_MEDIA_TYPE, MediaType.class);
                            final var books = JsonPathExtractor.parseBooks(json, src, lookupSpec, barcode, requested, jsonMapper);
                            exchange.getIn().setBody(books.isEmpty() ? null : books.get(0));
                        });
            }

            if (src.search() != null && src.search().isConfigured()) {
                final var searchSpec = src.search();
                org.apache.camel.model.ProcessorDefinition<?> route = from("direct:custom-search-" + src.id())
                        .routeId("katalog-custom-search-" + src.id());
                if (src.rateLimitPerSecond() > 0) {
                    route = route.throttle(src.rateLimitPerSecond()).timePeriodMillis(1000);
                }
                route.process(exchange -> {
                            final var q = exchange.getIn().getHeader(HEADER_SEARCH_QUERY, MediaSearchQuery.class);
                            final var resolvedUrl = JsonPathExtractor.interpolateEnv(searchSpec.url())
                                    .replace("{query}", encodeOrEmpty(q.query()))
                                    .replace("{author}", encodeOrEmpty(q.author()))
                                    .replace("{genre}", encodeOrEmpty(q.genre()))
                                    .replace("{year}", q.year() != null ? String.valueOf(q.year()) : "")
                                    .replace("{lang}", q.normalizedLang() != null ? q.normalizedLang() : "")
                                    .replace("{limit}", String.valueOf(q.clampedLimit()));
                            final var sep = resolvedUrl.contains("?") ? "&" : "?";
                            exchange.getIn().setHeader(HEADER_TARGET_URL, resolvedUrl + sep + HTTP_OPTIONS);
                            exchange.getIn().setHeader(Exchange.HTTP_METHOD, "GET");
                            exchange.getIn().setHeader("User-Agent", USER_AGENT);
                            src.headers().forEach((k, v) ->
                                    exchange.getIn().setHeader(k, JsonPathExtractor.interpolateEnv(v)));
                        })
                        .toD("${header.katalogTargetUrl}")
                        .process(exchange -> {
                            final var status = exchange.getIn().getHeader(Exchange.HTTP_RESPONSE_CODE, Integer.class);
                            final var q = exchange.getIn().getHeader(HEADER_SEARCH_QUERY, MediaSearchQuery.class);
                            if (status == null || status != 200) {
                                exchange.getIn().setBody(java.util.List.of());
                                return;
                            }
                            final var json = exchange.getIn().getBody(String.class);
                            exchange.getIn().setBody(JsonPathExtractor.parseBooks(json, src, searchSpec, null, q.type(), jsonMapper));
                        });
            }
        }
    }

    @SuppressWarnings("unchecked")
    private java.util.concurrent.CompletableFuture<java.util.List<Book>> callSearchAsync(
            final String endpoint, final MediaSearchQuery q) {
        return java.util.concurrent.CompletableFuture.supplyAsync(() -> {
                    final var res = (java.util.List<Book>) internalProducer.requestBodyAndHeader(
                            endpoint, null, HEADER_SEARCH_QUERY, q, java.util.List.class);
                    return res != null ? res : java.util.List.<Book>of();
                })
                .orTimeout(SEARCH_FUTURE_TIMEOUT_MS, java.util.concurrent.TimeUnit.MILLISECONDS)
                .exceptionally(ex -> java.util.List.of());
    }

    private static String encodeOrEmpty(final String val) {
        return val != null && !val.isBlank() ? URLEncoder.encode(val.trim(), StandardCharsets.UTF_8) : "";
    }

    private static String toOpenLibraryLang(final String iso2) {
        return switch (iso2) {
            case "fr" -> "fre";
            case "en" -> "eng";
            case "es" -> "spa";
            case "de" -> "ger";
            case "it" -> "ita";
            case "pt" -> "por";
            case "ja" -> "jpn";
            default -> null;
        };
    }

    private static String toItunesCountry(final String iso2) {
        if (iso2 == null) {
            return "fr";
        }
        return switch (iso2) {
            case "en" -> "us";
            case "ja" -> "jp";
            default -> iso2;
        };
    }

    private static String toItunesLang(final String iso2) {
        return switch (iso2) {
            case "fr" -> "fr_fr";
            case "en" -> "en_us";
            case "es" -> "es_es";
            case "de" -> "de_de";
            case "it" -> "it_it";
            case "pt" -> "pt_pt";
            case "ja" -> "ja_jp";
            default -> "en_us";
        };
    }

    private static String stripTrailingSlash(final String url) {
        if (url == null) {
            return "";
        }
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
