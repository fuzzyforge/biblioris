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

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.fuzzyforge.katalog.configuration.KatalogConfiguration;
import io.fuzzyforge.katalog.model.MediaType;
import io.fuzzyforge.katalog.service.BookLookupService;
import io.yupiik.fusion.json.JsonMapper;
import io.yupiik.fusion.json.internal.JsonMapperImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MediaLookupRouteTest {

    private HttpServer server;
    private String baseUrl;
    private JsonMapper jsonMapper;
    private BookLookupService service;

    private final AtomicReference<StubResponse> bnfResponse = new AtomicReference<>(StubResponse.ok("<searchRetrieveResponse/>"));
    private final AtomicReference<StubResponse> openLibraryResponse = new AtomicReference<>(StubResponse.ok("{}"));
    private final AtomicReference<StubResponse> openLibrarySearchResponse = new AtomicReference<>(StubResponse.ok("{\"docs\":[]}"));
    private final AtomicReference<StubResponse> googleBooksResponse = new AtomicReference<>(StubResponse.ok("{\"totalItems\":0,\"items\":[]}"));
    private final AtomicReference<StubResponse> musicBrainzResponse = new AtomicReference<>(StubResponse.ok("{\"releases\":[]}"));
    private final AtomicReference<StubResponse> discogsResponse = new AtomicReference<>(StubResponse.ok("{\"results\":[]}"));
    private final AtomicReference<StubResponse> itunesResponse = new AtomicReference<>(StubResponse.ok("{\"results\":[]}"));

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/SRU", ex -> respond(ex, bnfResponse.get()));
        server.createContext("/api/books", ex -> respond(ex, openLibraryResponse.get()));
        server.createContext("/search.json", ex -> respond(ex, openLibrarySearchResponse.get()));
        server.createContext("/books/v1/volumes", ex -> respond(ex, googleBooksResponse.get()));
        server.createContext("/ws/2/release/", ex -> respond(ex, musicBrainzResponse.get()));
        server.createContext("/database/search", ex -> respond(ex, discogsResponse.get()));
        server.createContext("/search", ex -> respond(ex, itunesResponse.get()));
        server.start();

        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
        jsonMapper = new JsonMapperImpl(List.of(), c -> Optional.empty());
        final var config = new KatalogConfiguration(
                "",
                "test-discogs-token",
                baseUrl,
                baseUrl,
                baseUrl,
                baseUrl,
                baseUrl,
                baseUrl,
                baseUrl,
                false,
                "",
                "",
                "katalog-web",
                "");
        service = new BookLookupService(jsonMapper, config);
    }

    @AfterEach
    void tearDown() {
        if (service != null) {
            service.stop();
        }
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void lookupFrenchBdFromBnfSru() {
        bnfResponse.set(StubResponse.ok("""
                <srw:searchRetrieveResponse xmlns:srw="http://www.loc.gov/zing/srw/"
                                            xmlns:oai_dc="http://www.openarchives.org/OAI/2.0/oai_dc/"
                                            xmlns:dc="http://purl.org/dc/elements/1.1/">
                  <srw:records>
                    <srw:record>
                      <srw:recordData>
                        <oai_dc:dc>
                          <dc:title>Blacksad. 1, Quelque part entre les ombres / scénario Juan Díaz Canales</dc:title>
                          <dc:creator>Guarnido, Juanjo</dc:creator>
                          <dc:creator>Díaz Canales, Juan</dc:creator>
                          <dc:publisher>Dargaud</dc:publisher>
                          <dc:date>2000</dc:date>
                          <dc:subject>Bandes dessinées</dc:subject>
                          <dc:identifier>https://catalogue.bnf.fr/ark:/12148/cb37630594z</dc:identifier>
                        </oai_dc:dc>
                      </srw:recordData>
                    </srw:record>
                  </srw:records>
                </srw:searchRetrieveResponse>
                """));

        final var result = service.lookupByBarcode("978-2-205-04965-7", null);

        assertTrue(result.isPresent());
        final var book = result.get();
        assertEquals("9782205049657", book.isbn());
        assertEquals("Blacksad. 1, Quelque part entre les ombres", book.title());
        assertEquals("Guarnido, Juanjo, Díaz Canales, Juan", book.author());
        assertEquals("Dargaud", book.publisher());
        assertEquals(2000, book.publicationYear());
        assertEquals("BD", book.type());
        assertEquals("bnf", book.source());
        assertEquals(baseUrl + "/couverture?appName=NE&appVersion=1&ark=ark:/12148/cb37630594z", book.coverUrl());
    }

    @Test
    void fallbackToOpenLibraryWhenBnfFails() {
        bnfResponse.set(new StubResponse(503, "Service Unavailable"));
        openLibraryResponse.set(StubResponse.ok("""
                {
                  "ISBN:9781401207526": {
                    "title": "Watchmen",
                    "authors": [{"name": "Alan Moore"}, {"name": "Dave Gibbons"}],
                    "publishers": [{"name": "DC Comics"}],
                    "publish_date": "2005",
                    "subjects": [{"name": "Graphic novels"}],
                    "cover": {"medium": "https://covers.openlibrary.org/b/id/123-M.jpg"}
                  }
                }
                """));

        final var result = service.lookupByBarcode("9781401207526", null);

        assertTrue(result.isPresent());
        final var book = result.get();
        assertEquals("Watchmen", book.title());
        assertEquals("Alan Moore, Dave Gibbons", book.author());
        assertEquals("DC Comics", book.publisher());
        assertEquals(2005, book.publicationYear());
        assertEquals("COMICS", book.type());
        assertEquals("openlibrary", book.source());
        assertEquals("https://covers.openlibrary.org/b/id/123-M.jpg", book.coverUrl());
    }

    @Test
    void fallbackToGoogleBooksWhenBnfAndOpenLibraryMiss() {
        googleBooksResponse.set(StubResponse.ok("""
                {
                  "totalItems": 1,
                  "items": [
                    {
                      "volumeInfo": {
                        "title": "Dune",
                        "authors": ["Frank Herbert"],
                        "publisher": "Robert Laffont",
                        "publishedDate": "1965-08-01",
                        "imageLinks": {"thumbnail": "http://books.google.com/dune.jpg"}
                      }
                    }
                  ]
                }
                """));

        final var result = service.lookupByBarcode("9782221249482", MediaType.BOOK);

        assertTrue(result.isPresent());
        final var book = result.get();
        assertEquals("Dune", book.title());
        assertEquals("Frank Herbert", book.author());
        assertEquals("Robert Laffont", book.publisher());
        assertEquals(1965, book.publicationYear());
        assertEquals("BOOK", book.type());
        assertEquals("google-books", book.source());
        assertEquals("https://books.google.com/dune.jpg", book.coverUrl());
    }

    @Test
    void lookupVinylFromMusicBrainzByEan() {
        musicBrainzResponse.set(StubResponse.ok("""
                {
                  "releases": [
                    {
                      "id": "11111111-2222-3333-4444-555555555555",
                      "title": "Random Access Memories",
                      "date": "2013-05-17",
                      "artist-credit": [{"name": "Daft Punk"}],
                      "label-info": [{"label": {"name": "Columbia"}}],
                      "media": [{"format": "12\\" Vinyl"}],
                      "cover-art-archive": {"front": true}
                    }
                  ]
                }
                """));

        final var result = service.lookupByBarcode("0888837168618", null);

        assertTrue(result.isPresent());
        final var vinyl = result.get();
        assertEquals("0888837168618", vinyl.isbn());
        assertEquals("Random Access Memories", vinyl.title());
        assertEquals("Daft Punk", vinyl.author());
        assertEquals("Columbia", vinyl.publisher());
        assertEquals(2013, vinyl.publicationYear());
        assertEquals("VINYL", vinyl.type());
        assertEquals("musicbrainz", vinyl.source());
        assertEquals(baseUrl + "/release/11111111-2222-3333-4444-555555555555/front-250", vinyl.coverUrl());
    }

    @Test
    void fallbackToDiscogsWhenMusicBrainzMisses() {
        musicBrainzResponse.set(StubResponse.ok("{\"releases\":[]}"));
        discogsResponse.set(StubResponse.ok("""
                {
                  "results": [
                    {
                      "title": "Pink Floyd - The Dark Side Of The Moon",
                      "year": "1973",
                      "label": ["Harvest"],
                      "format": ["Vinyl", "LP", "Album"],
                      "cover_image": "https://img.discogs.com/dsotm.jpg"
                    }
                  ]
                }
                """));

        final var result = service.lookupByBarcode("5099902987613", MediaType.VINYL);

        assertTrue(result.isPresent());
        final var vinyl = result.get();
        assertEquals("The Dark Side Of The Moon", vinyl.title());
        assertEquals("Pink Floyd", vinyl.author());
        assertEquals("Harvest", vinyl.publisher());
        assertEquals(1973, vinyl.publicationYear());
        assertEquals("VINYL", vinyl.type());
        assertEquals("discogs", vinyl.source());
        assertEquals("https://img.discogs.com/dsotm.jpg", vinyl.coverUrl());
    }

    @Test
    void returnsEmptyWhenNoSourceMatches() {
        final var result = service.lookupByBarcode("9780000000000", null);
        assertTrue(result.isEmpty());
    }

    @Test
    void fusionProxyConstructorWithNullArgsDoesNotFail() {
        final var proxy = new BookLookupService(null, null);
        proxy.stop();
    }

    @Test
    void searchBooksAggregatesGoogleAndOpenLibraryWithDeduplication() {
        googleBooksResponse.set(StubResponse.ok("""
                {
                  "totalItems": 1,
                  "items": [
                    {
                      "id": "gb-dune",
                      "volumeInfo": {
                        "title": "Dune",
                        "authors": ["Frank Herbert"],
                        "publisher": "Chilton Books",
                        "publishedDate": "1965-08-01",
                        "description": "Sur la planète désertique Arrakis, Paul Atréides découvre son destin.",
                        "categories": ["Science Fiction", "Classics"],
                        "industryIdentifiers": [
                          {"type": "ISBN_13", "identifier": "9780441172719"}
                        ],
                        "imageLinks": {"thumbnail": "http://books.google.com/dune-thumb.jpg"}
                      }
                    }
                  ]
                }
                """));
        openLibrarySearchResponse.set(StubResponse.ok("""
                {
                  "docs": [
                    {
                      "key": "/works/OL893415W",
                      "title": "Dune",
                      "author_name": ["Frank Herbert"],
                      "publisher": ["Chilton Books"],
                      "first_publish_year": 1965,
                      "isbn": ["9780441172719"],
                      "subject": ["Science Fiction", "Desert planets"],
                      "cover_i": 12345
                    },
                    {
                      "key": "/works/OL893420W",
                      "title": "Dune Messiah",
                      "author_name": ["Frank Herbert"],
                      "publisher": ["Putnam"],
                      "first_publish_year": 1969,
                      "isbn": ["9780441172696"],
                      "subject": ["Science Fiction", "Space Opera"],
                      "first_sentence": ["Twelve years after ascending the throne, Paul Muad'Dib faces a conspiracy."],
                      "cover_i": 67890
                    }
                  ]
                }
                """));

        final var results = service.search(new MediaSearchQuery("Dune", "Frank Herbert", null, "Science Fiction", MediaType.BOOK, 10));

        assertEquals(2, results.size());
        final var dune = results.get(0);
        assertEquals("9780441172719", dune.isbn());
        assertEquals("Dune", dune.title());
        assertEquals("Frank Herbert", dune.author());
        assertEquals(1965, dune.publicationYear());
        assertEquals("Science Fiction, Classics", dune.tags());
        assertTrue(dune.summary().contains("Arrakis"));
        assertEquals("https://books.google.com/dune-thumb.jpg", dune.coverUrl());

        final var messiah = results.get(1);
        assertEquals("9780441172696", messiah.isbn());
        assertEquals("Dune Messiah", messiah.title());
        assertEquals("openlibrary", messiah.source());
        assertEquals("https://covers.openlibrary.org/b/id/67890-M.jpg", messiah.coverUrl());
        assertTrue(messiah.summary().contains("conspiracy"));
    }

    @Test
    void searchMusicFromMusicBrainzExtractsTagsAndCover() {
        musicBrainzResponse.set(StubResponse.ok("""
                {
                  "releases": [
                    {
                      "id": "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee",
                      "title": "Dopesmoker",
                      "date": "2003-04-22",
                      "barcode": "808720015812",
                      "artist-credit": [{"name": "Sleep"}],
                      "label-info": [{"label": {"name": "Southern Lord"}}],
                      "media": [{"format": "12\\" Vinyl"}],
                      "tags": [{"name": "stoner metal"}, {"name": "doom metal"}],
                      "cover-art-archive": {"front": true}
                    }
                  ]
                }
                """));

        final var results = service.search(new MediaSearchQuery("Dopesmoker", "Sleep", 2003, "doom metal", MediaType.VINYL, 10));

        assertEquals(1, results.size());
        final var vinyl = results.get(0);
        assertEquals("808720015812", vinyl.isbn());
        assertEquals("Dopesmoker", vinyl.title());
        assertEquals("Sleep", vinyl.author());
        assertEquals("Southern Lord", vinyl.publisher());
        assertEquals(2003, vinyl.publicationYear());
        assertEquals("VINYL", vinyl.type());
        assertEquals("stoner metal, doom metal", vinyl.tags());
        assertEquals(baseUrl + "/release/aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee/front-250", vinyl.coverUrl());
    }

    @Test
    void searchBooksIncludesItunesHdCoversAndBnfSru() {
        itunesResponse.set(StubResponse.ok("""
                {
                  "results": [
                    {
                      "trackId": 998877,
                      "trackName": "Absolute Batman (2024-) #1",
                      "artistName": "Scott Snyder & Nick Dragotta",
                      "releaseDate": "2024-10-09T07:00:00Z",
                      "artworkUrl100": "https://is1-ssl.mzstatic.com/image/thumb/100x100bb.jpg",
                      "description": "<p>Un nouveau Batman sans fortune ni manoir dans la ville de Gotham.</p>",
                      "genres": ["Comics & Graphic Novels", "Superheroes"]
                    },
                    {
                      "trackId": 998878,
                      "trackName": "Absolute Batman - Bd. 6",
                      "artistName": "Scott Snyder",
                      "releaseDate": "2026-01-01T00:00:00Z",
                      "description": "DER JOKER: MYTHOS UND MONSTER. Im Absolute-Universum geht der ohne Vermögen aufgewachsene Bruce Wayne mit Alfred gegen die Gang vor."
                    },
                    {
                      "trackId": 998879,
                      "trackName": "Absolute Batman #2",
                      "artistName": "Scott Snyder",
                      "releaseDate": "2024-11-01T00:00:00Z",
                      "description": "Without the mansion, without the money, without the butler, what is left is the Absolute Dark Knight!"
                    }
                  ]
                }
                """));
        bnfResponse.set(StubResponse.ok("""
                <srw:searchRetrieveResponse xmlns:srw="http://www.loc.gov/zing/srw/"
                                            xmlns:oai_dc="http://www.openarchives.org/OAI/2.0/oai_dc/"
                                            xmlns:dc="http://purl.org/dc/elements/1.1/">
                  <srw:records>
                    <srw:record>
                      <srw:recordData>
                        <oai_dc:dc>
                          <dc:title>Absolute Batman : Le zoo / scénario Scott Snyder</dc:title>
                          <dc:creator>Snyder, Scott</dc:creator>
                          <dc:publisher>Urban Comics</dc:publisher>
                          <dc:date>2025</dc:date>
                          <dc:subject>Comics</dc:subject>
                          <dc:identifier>https://catalogue.bnf.fr/ark:/12148/cb49999999z</dc:identifier>
                          <dc:identifier>ISBN 979-10-268-2999-7</dc:identifier>
                        </oai_dc:dc>
                      </srw:recordData>
                    </srw:record>
                  </srw:records>
                </srw:searchRetrieveResponse>
                """));

        final var results = service.search(new MediaSearchQuery("Absolute Batman", null, null, null, MediaType.COMICS, "fr", 10));

        assertEquals(2, results.size());
        // En lang=fr, la BnF (éditions VF officielles) passe en premier, puis Apple Books en complément
        assertEquals("Absolute Batman : Le zoo", results.get(0).title());
        assertEquals("bnf", results.get(0).source());
        assertEquals("Urban Comics", results.get(0).publisher());
        assertEquals("9791026829997", results.get(0).isbn());

        assertEquals("Absolute Batman (2024-) #1", results.get(1).title());
        assertEquals("itunes", results.get(1).source());
        assertEquals("https://is1-ssl.mzstatic.com/image/thumb/600x600bb.jpg", results.get(1).coverUrl());
        assertTrue(results.get(1).summary().contains("nouveau Batman"));

        // Single-source progressive search
        final var bnfOnly = service.searchSingleSource("bnf", new MediaSearchQuery("Absolute Batman", null, null, null, MediaType.COMICS, "fr", 5));
        assertEquals(1, bnfOnly.size());
        assertEquals("bnf", bnfOnly.get(0).source());
    }

    @Test
    void customSourceFromJsonConfigWorksForLookupAndSearch() throws Exception {
        final var customServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        customServer.createContext("/v1/lookup", ex -> respond(ex, StubResponse.ok("""
                {
                  "data": {
                    "items": [
                      {
                        "title": "L'Incal Intégrale",
                        "creators": [{"name": "Jodorowsky"}, {"name": "Moebius"}],
                        "publisher": {"name": "Les Humanoïdes Associés"},
                        "release_date": "1981-05-01",
                        "cover": {"url": "http://img.custom.test/incal.jpg"},
                        "series": "L'Incal",
                        "volume": "1",
                        "synopsis": "John Difool plonge dans la cité-puits.",
                        "genres": ["Science-Fiction", "Bande dessinée"]
                      }
                    ]
                  }
                }
                """)));
        customServer.createContext("/v1/search", ex -> respond(ex, StubResponse.ok("""
                {
                  "results": [
                    {
                      "isbn13": "9782731622010",
                      "title": "Arzach",
                      "creators": ["Moebius"],
                      "release_date": "1976",
                      "genres": ["Science-Fiction"]
                    }
                  ]
                }
                """)));
        customServer.start();
        final var customBase = "http://127.0.0.1:" + customServer.getAddress().getPort();
        final var tmpFile = java.nio.file.Files.createTempFile("katalog-sources-", ".json");
        try {
            java.nio.file.Files.writeString(tmpFile, """
                    [
                      {
                        "id": "custom-bd",
                        "name": "Ma Base BD",
                        "enabled": true,
                        "kind": "BOOK",
                        "priority": "BEFORE_BUILTIN",
                        "rateLimitPerSecond": 5,
                        "headers": {
                          "X-Custom-Source": "katalog-test"
                        },
                        "barcodeLookup": {
                          "url": "%s/v1/lookup?isbn={barcode}",
                          "itemsPath": "data.items",
                          "fields": {
                            "title": "title",
                            "author": "creators",
                            "publisher": "publisher.name",
                            "year": "release_date",
                            "coverUrl": "cover.url",
                            "series": "series",
                            "volume": "volume",
                            "summary": "synopsis",
                            "tags": "genres"
                          }
                        },
                        "search": {
                          "url": "%s/v1/search?q={query}&limit={limit}",
                          "itemsPath": "results",
                          "fields": {
                            "isbn": "isbn13",
                            "title": "title",
                            "author": "creators",
                            "year": "release_date",
                            "tags": "genres"
                          }
                        }
                      }
                    ]
                    """.formatted(customBase, customBase));

            final var cfg = new KatalogConfiguration(
                    "", "", baseUrl, baseUrl, baseUrl, baseUrl, baseUrl, baseUrl, baseUrl,
                    false, "", "", "katalog-web", tmpFile.toString());
            final var customService = new BookLookupService(jsonMapper, cfg);
            try {
                // 1. Lookup BEFORE_BUILTIN
                final var found = customService.lookupByBarcode("9782731622003", MediaType.BD);
                assertTrue(found.isPresent());
                assertEquals("L'Incal Intégrale", found.get().title());
                assertEquals("Jodorowsky, Moebius", found.get().author());
                assertEquals("Les Humanoïdes Associés", found.get().publisher());
                assertEquals(1981, found.get().publicationYear());
                assertEquals("L'Incal", found.get().series());
                assertEquals("1", found.get().volume());
                assertEquals("custom-bd", found.get().source());
                assertEquals("https://img.custom.test/incal.jpg", found.get().coverUrl());
                assertEquals("Science-Fiction, Bande dessinée", found.get().tags());

                // 2. Search aggregated
                final var results = customService.search(new MediaSearchQuery("Arzach", null, null, null, MediaType.BD, 10));
                assertEquals(1, results.size());
                assertEquals("Arzach", results.get(0).title());
                assertEquals("custom-bd", results.get(0).source());

                // 3. Active sources list
                assertTrue(customService.listActiveSources().stream()
                        .anyMatch(s -> "custom-bd".equals(s.id()) && s.custom() && s.supportsLookup() && s.supportsSearch()));

                // 4. Env interpolation
                assertEquals("Bearer secret-123",
                        JsonPathExtractor.interpolateEnv("Bearer ${MY_TOKEN}", k -> "MY_TOKEN".equals(k) ? "secret-123" : null));
            } finally {
                customService.stop();
            }
        } finally {
            customServer.stop(0);
            java.nio.file.Files.deleteIfExists(tmpFile);
        }
    }

    private static void respond(final HttpExchange ex, final StubResponse stub) throws IOException {
        final byte[] bytes = stub.body.getBytes(StandardCharsets.UTF_8);
        ex.sendResponseHeaders(stub.status, bytes.length);
        try (var out = ex.getResponseBody()) {
            out.write(bytes);
        }
    }

    private record StubResponse(int status, String body) {
        static StubResponse ok(final String body) {
            return new StubResponse(200, body);
        }
    }
}
