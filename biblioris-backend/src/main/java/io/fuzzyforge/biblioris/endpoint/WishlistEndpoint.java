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

package io.fuzzyforge.biblioris.endpoint;

import io.fuzzyforge.biblioris.model.WishlistItem;
import io.fuzzyforge.biblioris.persistence.WishlistEntity;
import io.fuzzyforge.biblioris.repository.BookRepository;
import io.fuzzyforge.biblioris.repository.WishlistRepository;
import io.fuzzyforge.biblioris.security.OidcAuthService;
import io.yupiik.fusion.framework.api.scope.ApplicationScoped;
import io.yupiik.fusion.framework.build.api.http.HttpMatcher;
import io.yupiik.fusion.http.server.api.Request;
import io.yupiik.fusion.http.server.api.Response;
import io.yupiik.fusion.json.JsonMapper;

import java.util.logging.Logger;

@ApplicationScoped
public class WishlistEndpoint {

    private static final Logger log = Logger.getLogger(WishlistEndpoint.class.getName());
    private static final String BASE = "/api/wishlist/";

    private final JsonMapper jsonMapper;
    private final WishlistRepository wishlistRepository;
    private final BookRepository bookRepository;
    private final OidcAuthService authService;

    public WishlistEndpoint(final JsonMapper jsonMapper,
                            final WishlistRepository wishlistRepository,
                            final BookRepository bookRepository,
                            final OidcAuthService authService) {
        this.jsonMapper = jsonMapper;
        this.wishlistRepository = wishlistRepository;
        this.bookRepository = bookRepository;
        this.authService = authService;
    }

    @HttpMatcher(methods = "GET", path = "/api/wishlist", pathMatching = HttpMatcher.PathMatching.EXACT)
    public Response findAll(final Request request) {
        final var userIdOpt = authService.resolveUserId(request);
        if (userIdOpt.isEmpty()) {
            return unauthorized();
        }
        final var items = wishlistRepository.findAllByUserId(userIdOpt.get())
                .stream()
                .map(e -> new WishlistItem(e.id(), e.bookId(), e.addedAt()))
                .toList();
        return Response.of()
                .status(200)
                .header("Content-Type", "application/json")
                .body(jsonMapper.toString(items))
                .build();
    }

    @HttpMatcher(methods = "POST", path = "/api/wishlist/", pathMatching = HttpMatcher.PathMatching.STARTS_WITH)
    public Response add(final Request request) {
        final var userIdOpt = authService.resolveUserId(request);
        if (userIdOpt.isEmpty()) {
            return unauthorized();
        }
        final var userId = userIdOpt.get();
        final var bookId = request.path().substring(BASE.length());
        log.info("Ajout wishlist pour userId=" + userId + ", bookId=" + bookId);

        final var book = bookRepository.findById(bookId);
        if (book.isEmpty()) {
            return Response.of()
                    .status(404)
                    .header("Content-Type", "application/json")
                    .body("{\"error\":\"Élément non trouvé\"}")
                    .build();
        }

        final var existing = wishlistRepository.findByUserIdAndBookId(userId, bookId);
        if (existing.isPresent()) {
            return Response.of()
                    .status(409)
                    .header("Content-Type", "application/json")
                    .body("{\"error\":\"Élément déjà dans la wishlist\"}")
                    .build();
        }
        final var entity = new WishlistEntity(null, userId, bookId, null);
        final var saved = wishlistRepository.save(entity);
        return Response.of()
                .status(201)
                .header("Content-Type", "application/json")
                .body(jsonMapper.toString(new WishlistItem(
                        saved.id(), saved.bookId(), saved.addedAt())))
                .build();
    }

    @HttpMatcher(methods = "DELETE", path = "/api/wishlist/", pathMatching = HttpMatcher.PathMatching.STARTS_WITH)
    public Response remove(final Request request) {
        final var userIdOpt = authService.resolveUserId(request);
        if (userIdOpt.isEmpty()) {
            return unauthorized();
        }
        final var userId = userIdOpt.get();
        final var id = request.path().substring(BASE.length());
        log.info("Suppression wishlist id : " + id);
        wishlistRepository.delete(userId, id);
        return Response.of()
                .status(204)
                .build();
    }

    private static Response unauthorized() {
        return Response.of()
                .status(401)
                .header("Content-Type", "application/json")
                .body("{\"error\":\"Authentification requise\"}")
                .build();
    }
}
