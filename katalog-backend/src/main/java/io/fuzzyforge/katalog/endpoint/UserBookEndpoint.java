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

import io.fuzzyforge.katalog.model.UserBook;
import io.fuzzyforge.katalog.persistence.UserBookEntity;
import io.fuzzyforge.katalog.repository.UserBookRepository;
import io.fuzzyforge.katalog.security.OidcAuthService;
import io.yupiik.fusion.framework.api.scope.ApplicationScoped;
import io.yupiik.fusion.framework.build.api.http.HttpMatcher;
import io.yupiik.fusion.http.server.api.Request;
import io.yupiik.fusion.http.server.api.Response;
import io.yupiik.fusion.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.logging.Logger;

@ApplicationScoped
public class UserBookEndpoint {

    private static final Logger log = Logger.getLogger(UserBookEndpoint.class.getName());
    private static final String BASE = "/api/user-books/";

    private final JsonMapper jsonMapper;
    private final UserBookRepository userBookRepository;
    private final OidcAuthService authService;

    public UserBookEndpoint(final JsonMapper jsonMapper,
                            final UserBookRepository userBookRepository,
                            final OidcAuthService authService) {
        this.jsonMapper = jsonMapper;
        this.userBookRepository = userBookRepository;
        this.authService = authService;
    }

    @HttpMatcher(methods = "GET", path = "/api/user-books", pathMatching = HttpMatcher.PathMatching.EXACT)
    public Response findAll(final Request request) {
        final var userIdOpt = authService.resolveUserId(request);
        if (userIdOpt.isEmpty()) {
            return unauthorized();
        }
        final var userBooks = userBookRepository.findAllByUserId(userIdOpt.get())
                .stream()
                .map(UserBookEntity::toModel)
                .toList();
        return Response.of()
                .status(200)
                .header("Content-Type", "application/json")
                .body(jsonMapper.toString(userBooks))
                .build();
    }

    @HttpMatcher(methods = "POST", path = "/api/user-books/", pathMatching = HttpMatcher.PathMatching.STARTS_WITH)
    public Response create(final Request request) {
        final var userIdOpt = authService.resolveUserId(request);
        if (userIdOpt.isEmpty()) {
            return unauthorized();
        }
        final var userId = userIdOpt.get();
        final var bookId = request.path().substring(BASE.length());
        log.info("Ajout user-book pour userId=" + userId + ", bookId=" + bookId);
        final var existing = userBookRepository.findByUserIdAndBookId(userId, bookId);
        if (existing.isPresent()) {
            return Response.of()
                    .status(409)
                    .header("Content-Type", "application/json")
                    .body("{\"error\":\"Élément déjà dans votre bibliothèque\"}")
                    .build();
        }
        final var entity = new UserBookEntity(null, userId, bookId, "TO_READ", null, null, null, null, null, null);
        final var saved = userBookRepository.save(entity);
        return Response.of()
                .status(201)
                .header("Content-Type", "application/json")
                .body(jsonMapper.toString(saved.toModel()))
                .build();
    }

    @HttpMatcher(methods = "PUT", path = "/api/user-books/", pathMatching = HttpMatcher.PathMatching.STARTS_WITH)
    public Response update(final Request request, final UserBook userBook) {
        final var userIdOpt = authService.resolveUserId(request);
        if (userIdOpt.isEmpty()) {
            return unauthorized();
        }
        final var userId = userIdOpt.get();
        final var id = request.path().substring(BASE.length());
        log.info("Mise à jour user-book id : " + id);
        final var existing = userBookRepository.findById(id)
                .filter(e -> userId.equals(e.userId()));
        if (existing.isEmpty()) {
            return Response.of()
                    .status(404)
                    .header("Content-Type", "application/json")
                    .body("{\"error\":\"UserBook non trouvé\"}")
                    .build();
        }
        final var current = existing.get();
        final var normalizedLocation = userBook.location() != null && !userBook.location().isBlank()
                ? userBook.location().trim()
                : null;
        final var normalizedLoanedTo = userBook.loanedTo() != null && !userBook.loanedTo().isBlank()
                ? userBook.loanedTo().trim()
                : null;
        final LocalDateTime normalizedLoanedAt;
        if (normalizedLoanedTo == null) {
            normalizedLoanedAt = null;
        } else if (userBook.loanedAt() != null) {
            normalizedLoanedAt = userBook.loanedAt();
        } else if (normalizedLoanedTo.equals(current.loanedTo()) && current.loanedAt() != null) {
            normalizedLoanedAt = current.loanedAt();
        } else {
            normalizedLoanedAt = LocalDateTime.now();
        }
        final var normalizedRating = userBook.rating() != null && userBook.rating() >= 1 && userBook.rating() <= 5
                ? userBook.rating()
                : null;
        final var entity = new UserBookEntity(
                id,
                userId,
                current.bookId(),
                userBook.status() != null ? userBook.status() : current.status(),
                normalizedRating,
                userBook.review(),
                normalizedLocation,
                normalizedLoanedTo,
                normalizedLoanedAt,
                current.addedAt());
        final var updated = userBookRepository.update(entity);
        return Response.of()
                .status(200)
                .header("Content-Type", "application/json")
                .body(jsonMapper.toString(updated.toModel()))
                .build();
    }

    @HttpMatcher(methods = "DELETE", path = "/api/user-books/", pathMatching = HttpMatcher.PathMatching.STARTS_WITH)
    public Response delete(final Request request) {
        final var userIdOpt = authService.resolveUserId(request);
        if (userIdOpt.isEmpty()) {
            return unauthorized();
        }
        final var userId = userIdOpt.get();
        final var id = request.path().substring(BASE.length());
        log.info("Suppression user-book id=" + id + " pour userId=" + userId);
        userBookRepository.delete(userId, id);
        return Response.of().status(204).build();
    }

    private static Response unauthorized() {
        return Response.of()
                .status(401)
                .header("Content-Type", "application/json")
                .body("{\"error\":\"Authentification requise\"}")
                .build();
    }
}
