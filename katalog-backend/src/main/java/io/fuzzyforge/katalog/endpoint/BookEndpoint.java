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

package io.fuzzyforge.katalog.endpoint;

import io.fuzzyforge.katalog.lookup.MediaParsers;
import io.fuzzyforge.katalog.lookup.MediaSearchQuery;
import io.fuzzyforge.katalog.model.BarcodeCheckResult;
import io.fuzzyforge.katalog.model.Book;
import io.fuzzyforge.katalog.model.ErrorResponse;
import io.fuzzyforge.katalog.model.MediaType;
import io.fuzzyforge.katalog.persistence.BookEntity;
import io.fuzzyforge.katalog.repository.BookRepository;
import io.fuzzyforge.katalog.repository.UserBookRepository;
import io.fuzzyforge.katalog.repository.WishlistRepository;
import io.fuzzyforge.katalog.security.OidcAuthService;
import io.fuzzyforge.katalog.service.BookLookupService;
import io.yupiik.fusion.framework.api.scope.ApplicationScoped;
import io.yupiik.fusion.framework.build.api.http.HttpMatcher;
import io.yupiik.fusion.http.server.api.Request;
import io.yupiik.fusion.http.server.api.Response;
import io.yupiik.fusion.json.JsonMapper;

import java.util.logging.Logger;

@ApplicationScoped
public class BookEndpoint {

    private static final Logger log = Logger.getLogger(BookEndpoint.class.getName());
    private static final String BASE = "/api/books/";
    private static final String LOOKUP_PREFIX = "/api/books/lookup/";
    private static final String CHECK_PREFIX = "/api/books/check/";
    private static final String ADD_PREFIX = "/api/books/add/";

    private final JsonMapper jsonMapper;
    private final BookLookupService bookLookupService;
    private final BookRepository bookRepository;
    private final UserBookRepository userBookRepository;
    private final WishlistRepository wishlistRepository;
    private final OidcAuthService authService;

    public BookEndpoint(final JsonMapper jsonMapper,
                        final BookLookupService bookLookupService,
                        final BookRepository bookRepository,
                        final UserBookRepository userBookRepository,
                        final WishlistRepository wishlistRepository,
                        final OidcAuthService authService) {
        this.jsonMapper = jsonMapper;
        this.bookLookupService = bookLookupService;
        this.bookRepository = bookRepository;
        this.userBookRepository = userBookRepository;
        this.wishlistRepository = wishlistRepository;
        this.authService = authService;
    }

    @HttpMatcher(methods = "GET", path = "/api/books", pathMatching = HttpMatcher.PathMatching.EXACT)
    public Response findAll(final Request request) {
        if (authService.resolveUserId(request).isEmpty()) {
            return unauthorized();
        }
        final var books = bookRepository.findAll()
                .stream()
                .map(BookEntity::toBook)
                .toList();
        return Response.of()
                .status(200)
                .header("Content-Type", "application/json")
                .body(jsonMapper.toString(books))
                .build();
    }

    @HttpMatcher(methods = "POST", path = "/api/books", pathMatching = HttpMatcher.PathMatching.EXACT)
    public Response createManual(final Request request, final Book input) {
        if (authService.resolveUserId(request).isEmpty()) {
            return unauthorized();
        }
        final var barcode = MediaParsers.normalizeBarcode(input.isbn());
        if (barcode.isBlank() || input.title() == null || input.title().isBlank()) {
            return Response.of()
                    .status(400)
                    .header("Content-Type", "application/json")
                    .body("{\"error\":\"Les champs isbn (code-barres) et title sont obligatoires\"}")
                    .build();
        }
        if (bookRepository.findByIsbn(barcode).isPresent()) {
            return Response.of()
                    .status(409)
                    .header("Content-Type", "application/json")
                    .body("{\"error\":\"Élément déjà présent dans le catalogue\"}")
                    .build();
        }
        final var type = MediaType.fromStringOrNull(input.type());
        final var source = input.source() != null && !input.source().isBlank() ? input.source().trim() : "manual";
        final var normalized = new Book(
                null,
                barcode,
                input.title().trim(),
                input.author() != null ? input.author().trim() : "Inconnu",
                input.publisher(),
                input.coverUrl(),
                (type != null ? type : MediaType.BOOK).name(),
                input.publicationYear(),
                input.series(),
                input.volume(),
                source,
                input.summary(),
                input.tags());
        final var saved = bookRepository.save(BookEntity.from(normalized));
        return Response.of()
                .status(201)
                .header("Content-Type", "application/json")
                .body(jsonMapper.toString(saved.toBook()))
                .build();
    }

    @HttpMatcher(methods = "PUT", path = "/api/books/", pathMatching = HttpMatcher.PathMatching.STARTS_WITH)
    public Response updateMetadata(final Request request, final Book input) {
        if (authService.resolveUserId(request).isEmpty()) {
            return unauthorized();
        }
        final var id = request.path().substring(BASE.length());
        final var existingOpt = bookRepository.findById(id);
        if (existingOpt.isEmpty()) {
            return Response.of()
                    .status(404)
                    .header("Content-Type", "application/json")
                    .body("{\"error\":\"Fiche média introuvable\"}")
                    .build();
        }
        final var cur = existingOpt.get();
        final var updatedEntity = new BookEntity(
                cur.id(),
                cur.isbn(),
                input.title() != null && !input.title().isBlank() ? input.title().trim() : cur.title(),
                input.author() != null && !input.author().isBlank() ? input.author().trim() : cur.author(),
                input.publisher() != null ? (input.publisher().isBlank() ? null : input.publisher().trim()) : cur.publisher(),
                input.coverUrl() != null ? (input.coverUrl().isBlank() ? null : input.coverUrl().trim()) : cur.coverUrl(),
                input.type() != null && !input.type().isBlank() ? input.type().trim() : cur.type(),
                input.publicationYear() > 0 ? input.publicationYear() : cur.publicationYear(),
                input.series() != null ? (input.series().isBlank() ? null : input.series().trim()) : cur.series(),
                input.volume() != null ? (input.volume().isBlank() ? null : input.volume().trim()) : cur.volume(),
                cur.source(),
                input.summary() != null ? (input.summary().isBlank() ? null : input.summary().trim()) : cur.summary(),
                input.tags() != null ? (input.tags().isBlank() ? null : input.tags().trim()) : cur.tags());
        final var saved = bookRepository.update(updatedEntity);
        return Response.of()
                .status(200)
                .header("Content-Type", "application/json")
                .body(jsonMapper.toString(saved.toBook()))
                .build();
    }

    @HttpMatcher(methods = "GET", path = "/api/books/search", pathMatching = HttpMatcher.PathMatching.EXACT)
    public Response search(final Request request) {
        if (authService.resolveUserId(request).isEmpty()) {
            return unauthorized();
        }
        final var q = request.parameter("q");
        final var author = request.parameter("author");
        final var genre = request.parameter("genre");
        final var yearParam = request.parameter("year");
        final var limitParam = request.parameter("limit");
        final var lang = request.parameter("lang");
        final var source = request.parameter("source");
        final var type = MediaType.fromStringOrNull(request.parameter("type"));

        Integer year = null;
        if (yearParam != null && !yearParam.isBlank()) {
            try {
                year = Integer.parseInt(yearParam.trim());
            } catch (final NumberFormatException ignored) {
                // ignore invalid year
            }
        }
        int limit = 12;
        if (limitParam != null && !limitParam.isBlank()) {
            try {
                limit = Integer.parseInt(limitParam.trim());
            } catch (final NumberFormatException ignored) {
                // keep default
            }
        }

        final var query = new MediaSearchQuery(q, author, year, genre, type, lang, limit);
        if (query.isEmpty()) {
            return Response.of()
                    .status(400)
                    .header("Content-Type", "application/json")
                    .body("{\"error\":\"Renseignez au moins un critère (q, author, genre ou year)\"}")
                    .build();
        }
        final var results = source != null && !source.isBlank()
                ? bookLookupService.searchSingleSource(source.trim(), query)
                : bookLookupService.search(query);
        return Response.of()
                .status(200)
                .header("Content-Type", "application/json")
                .body(jsonMapper.toString(results))
                .build();
    }

    @HttpMatcher(methods = "GET", path = "/api/books/check/", pathMatching = HttpMatcher.PathMatching.STARTS_WITH)
    public Response checkBarcode(final Request request) {
        final var userIdOpt = authService.resolveUserId(request);
        if (userIdOpt.isEmpty()) {
            return unauthorized();
        }
        final var userId = userIdOpt.get();
        final var barcode = MediaParsers.normalizeBarcode(request.path().substring(CHECK_PREFIX.length()));
        final var requestedType = MediaType.fromStringOrNull(request.parameter("type"));
        log.info("Check magasin code-barres=" + barcode + ", userId=" + userId);

        final var existingBookOpt = bookRepository.findByIsbn(barcode);
        if (existingBookOpt.isPresent()) {
            final var book = existingBookOpt.get().toBook();
            final var ownedByOthers = userBookRepository.countOtherOwners(book.id(), userId);
            final var userBookOpt = userBookRepository.findByUserIdAndBookId(userId, book.id());
            if (userBookOpt.isPresent()) {
                return Response.of()
                        .status(200)
                        .header("Content-Type", "application/json")
                        .body(jsonMapper.toString(new BarcodeCheckResult(
                                barcode, "IN_LIBRARY", book, userBookOpt.get().toModel(), null, ownedByOthers)))
                        .build();
            }
            final var wishlistOpt = wishlistRepository.findByUserIdAndBookId(userId, book.id());
            if (wishlistOpt.isPresent()) {
                return Response.of()
                        .status(200)
                        .header("Content-Type", "application/json")
                        .body(jsonMapper.toString(new BarcodeCheckResult(
                                barcode, "IN_WISHLIST", book, null, wishlistOpt.get().id(), ownedByOthers)))
                        .build();
            }
            return Response.of()
                    .status(200)
                    .header("Content-Type", "application/json")
                    .body(jsonMapper.toString(new BarcodeCheckResult(
                            barcode, "AVAILABLE", book, null, null, ownedByOthers)))
                    .build();
        }

        final var lookedUp = bookLookupService.lookupByBarcode(barcode, requestedType);
        final var result = lookedUp
                .map(book -> new BarcodeCheckResult(barcode, "AVAILABLE", book, null, null, 0))
                .orElseGet(() -> new BarcodeCheckResult(barcode, "NOT_FOUND", null, null, null, 0));
        return Response.of()
                .status(200)
                .header("Content-Type", "application/json")
                .body(jsonMapper.toString(result))
                .build();
    }

    @HttpMatcher(methods = "GET", path = "/api/books/lookup/", pathMatching = HttpMatcher.PathMatching.STARTS_WITH)
    public Response lookupByIsbn(final Request request) {
        if (authService.resolveUserId(request).isEmpty()) {
            return unauthorized();
        }
        final var barcode = MediaParsers.normalizeBarcode(request.path().substring(LOOKUP_PREFIX.length()));
        final var requestedType = MediaType.fromStringOrNull(request.parameter("type"));
        log.info("Lookup code-barres=" + barcode + ", type=" + requestedType);
        return bookLookupService.lookupByBarcode(barcode, requestedType)
                .map(book -> Response.of()
                        .status(200)
                        .header("Content-Type", "application/json")
                        .body(jsonMapper.toString(book))
                        .build())
                .orElse(Response.of()
                        .status(404)
                        .header("Content-Type", "application/json")
                        .body(jsonMapper.toString(new ErrorResponse("Élément non trouvé pour le code-barres: " + barcode)))
                        .build());
    }

    @HttpMatcher(methods = "POST", path = "/api/books/add/", pathMatching = HttpMatcher.PathMatching.STARTS_WITH)
    public Response addByIsbn(final Request request) {
        if (authService.resolveUserId(request).isEmpty()) {
            return unauthorized();
        }
        final var barcode = MediaParsers.normalizeBarcode(request.path().substring(ADD_PREFIX.length()));
        final var requestedType = MediaType.fromStringOrNull(request.parameter("type"));
        log.info("Ajout code-barres=" + barcode + ", type=" + requestedType);
        if (bookRepository.findByIsbn(barcode).isPresent()) {
            return Response.of()
                    .status(409)
                    .header("Content-Type", "application/json")
                    .body("{\"error\":\"Élément déjà dans la bibliothèque\"}")
                    .build();
        }
        return bookLookupService.lookupByBarcode(barcode, requestedType)
                .map(book -> {
                    final var entity = BookEntity.from(book);
                    final var saved = bookRepository.save(entity);
                    return Response.of()
                            .status(201)
                            .header("Content-Type", "application/json")
                            .body(jsonMapper.toString(saved.toBook()))
                            .build();
                })
                .orElse(Response.of()
                        .status(404)
                        .header("Content-Type", "application/json")
                        .body(jsonMapper.toString(new ErrorResponse("Élément non trouvé pour le code-barres: " + barcode)))
                        .build());
    }

    private static Response unauthorized() {
        return Response.of()
                .status(401)
                .header("Content-Type", "application/json")
                .body("{\"error\":\"Authentification requise\"}")
                .build();
    }
}
