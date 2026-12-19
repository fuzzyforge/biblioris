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

package io.fuzzyforge.biblioris.lookup;

import io.fuzzyforge.biblioris.configuration.BibliorisConfiguration;
import io.fuzzyforge.biblioris.model.Book;
import io.fuzzyforge.biblioris.model.MediaType;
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
    public static final String HEADER_BARCODE = "bibliorisBarcode";
    public static final String HEADER_MEDIA_TYPE = "bibliorisMediaType";
    private static final String HEADER_TARGET_URL = "bibliorisTargetUrl";

    private static final String USER_AGENT = "Biblioris/0.1 (https://github.com/fuzzyforge/biblioris)";
    private static final String HTTP_OPTIONS = "throwExceptionOnFailure=false&connectTimeout=5000&responseTimeout=8000";

    private final BibliorisConfiguration config;
    private final JsonMapper jsonMapper;

    public MediaLookupRouteBuilder(final BibliorisConfiguration config, final JsonMapper jsonMapper) {
        this.config = config;
        this.jsonMapper = jsonMapper;
    }

    @Override
    public void configure() {
        onException(Exception.class)
                .handled(true)
                .log(LoggingLevel.WARN, "Lookup source error for barcode ${header.bibliorisBarcode}: ${exception.message}")
                .setBody(constant((Object) null));

        from(DIRECT_LOOKUP_BARCODE)
                .routeId("biblioris-lookup-barcode")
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

        from("direct:lookup-book")
                .routeId("biblioris-lookup-book")
                .to("direct:lookup-bnf")
                .choice()
                    .when(body().isNull())
                        .to("direct:lookup-openlibrary")
                .end()
                .choice()
                    .when(body().isNull())
                        .to("direct:lookup-google-books")
                .end();

        from("direct:lookup-music")
                .routeId("biblioris-lookup-music")
                .to("direct:lookup-musicbrainz")
                .choice()
                    .when(exchange -> exchange.getIn().getBody(Book.class) == null
                            && config.discogsToken() != null && !config.discogsToken().isBlank())
                        .to("direct:lookup-discogs")
                .end();

        from("direct:lookup-bnf")
                .routeId("biblioris-lookup-bnf")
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
                .toD("${header.bibliorisTargetUrl}")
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
                .routeId("biblioris-lookup-openlibrary")
                .process(exchange -> {
                    final var barcode = exchange.getIn().getHeader(HEADER_BARCODE, String.class);
                    final var url = stripTrailingSlash(config.openLibraryBaseUrl())
                            + "/api/books?bibkeys=ISBN:" + barcode + "&format=json&jscmd=data&" + HTTP_OPTIONS;
                    exchange.getIn().setHeader(HEADER_TARGET_URL, url);
                    exchange.getIn().setHeader(Exchange.HTTP_METHOD, "GET");
                    exchange.getIn().setHeader("User-Agent", USER_AGENT);
                })
                .toD("${header.bibliorisTargetUrl}")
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
                .routeId("biblioris-lookup-google-books")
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
                .toD("${header.bibliorisTargetUrl}")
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
                .routeId("biblioris-lookup-musicbrainz")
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
                .toD("${header.bibliorisTargetUrl}")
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
                .routeId("biblioris-lookup-discogs")
                .process(exchange -> {
                    final var barcode = exchange.getIn().getHeader(HEADER_BARCODE, String.class);
                    final var url = stripTrailingSlash(config.discogsBaseUrl())
                            + "/database/search?barcode=" + barcode + "&type=release&per_page=1&" + HTTP_OPTIONS;
                    exchange.getIn().setHeader(HEADER_TARGET_URL, url);
                    exchange.getIn().setHeader(Exchange.HTTP_METHOD, "GET");
                    exchange.getIn().setHeader("User-Agent", USER_AGENT);
                    exchange.getIn().setHeader("Authorization", "Discogs token=" + config.discogsToken());
                })
                .toD("${header.bibliorisTargetUrl}")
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
    }

    private static String stripTrailingSlash(final String url) {
        if (url == null) {
            return "";
        }
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
