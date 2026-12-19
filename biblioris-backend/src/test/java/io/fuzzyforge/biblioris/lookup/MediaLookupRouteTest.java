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

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.fuzzyforge.biblioris.configuration.BibliorisConfiguration;
import io.fuzzyforge.biblioris.model.MediaType;
import io.fuzzyforge.biblioris.service.BookLookupService;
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
    private final AtomicReference<StubResponse> googleBooksResponse = new AtomicReference<>(StubResponse.ok("{\"totalItems\":0,\"items\":[]}"));
    private final AtomicReference<StubResponse> musicBrainzResponse = new AtomicReference<>(StubResponse.ok("{\"releases\":[]}"));
    private final AtomicReference<StubResponse> discogsResponse = new AtomicReference<>(StubResponse.ok("{\"results\":[]}"));

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/SRU", ex -> respond(ex, bnfResponse.get()));
        server.createContext("/api/books", ex -> respond(ex, openLibraryResponse.get()));
        server.createContext("/books/v1/volumes", ex -> respond(ex, googleBooksResponse.get()));
        server.createContext("/ws/2/release/", ex -> respond(ex, musicBrainzResponse.get()));
        server.createContext("/database/search", ex -> respond(ex, discogsResponse.get()));
        server.start();

        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
        jsonMapper = new JsonMapperImpl(List.of(), c -> Optional.empty());
        final var config = new BibliorisConfiguration(
                "",
                "test-discogs-token",
                baseUrl,
                baseUrl,
                baseUrl,
                baseUrl,
                baseUrl,
                baseUrl,
                false,
                "",
                "",
                "biblioris-web");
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
