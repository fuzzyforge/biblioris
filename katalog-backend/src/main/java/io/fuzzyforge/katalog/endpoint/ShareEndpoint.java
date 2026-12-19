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

import io.fuzzyforge.katalog.model.PublicWishlistItem;
import io.fuzzyforge.katalog.model.PublicWishlistResponse;
import io.fuzzyforge.katalog.model.ReserveRequest;
import io.fuzzyforge.katalog.model.ShareLink;
import io.fuzzyforge.katalog.persistence.BookEntity;
import io.fuzzyforge.katalog.persistence.UserShareEntity;
import io.fuzzyforge.katalog.persistence.WishlistEntity;
import io.fuzzyforge.katalog.repository.BookRepository;
import io.fuzzyforge.katalog.repository.UserShareRepository;
import io.fuzzyforge.katalog.repository.WishlistRepository;
import io.fuzzyforge.katalog.security.OidcAuthService;
import io.yupiik.fusion.framework.api.scope.ApplicationScoped;
import io.yupiik.fusion.framework.build.api.http.HttpMatcher;
import io.yupiik.fusion.http.server.api.Request;
import io.yupiik.fusion.http.server.api.Response;
import io.yupiik.fusion.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.function.Function;
import java.util.stream.Collectors;

@ApplicationScoped
public class ShareEndpoint {

    private static final String PUBLIC_PREFIX = "/api/public/wishlist/";

    private final JsonMapper jsonMapper;
    private final UserShareRepository shareRepository;
    private final WishlistRepository wishlistRepository;
    private final BookRepository bookRepository;
    private final OidcAuthService authService;

    public ShareEndpoint(final JsonMapper jsonMapper,
                         final UserShareRepository shareRepository,
                         final WishlistRepository wishlistRepository,
                         final BookRepository bookRepository,
                         final OidcAuthService authService) {
        this.jsonMapper = jsonMapper;
        this.shareRepository = shareRepository;
        this.wishlistRepository = wishlistRepository;
        this.bookRepository = bookRepository;
        this.authService = authService;
    }

    @HttpMatcher(methods = "GET", path = "/api/shares/wishlist", pathMatching = HttpMatcher.PathMatching.EXACT)
    public Response getShare(final Request request) {
        final var userIdOpt = authService.resolveUserId(request);
        if (userIdOpt.isEmpty()) {
            return unauthorized();
        }
        return shareRepository.findByUserId(userIdOpt.get())
                .map(s -> Response.of()
                        .status(200)
                        .header("Content-Type", "application/json")
                        .body(jsonMapper.toString(new ShareLink(s.token(), s.displayName(), s.createdAt())))
                        .build())
                .orElseGet(() -> Response.of().status(404).build());
    }

    @HttpMatcher(methods = "POST", path = "/api/shares/wishlist", pathMatching = HttpMatcher.PathMatching.EXACT)
    public Response createOrGetShare(final Request request, final ShareLink input) {
        final var userIdOpt = authService.resolveUserId(request);
        if (userIdOpt.isEmpty()) {
            return unauthorized();
        }
        final var userId = userIdOpt.get();
        final var existing = shareRepository.findByUserId(userId);
        if (existing.isPresent()) {
            final var s = existing.get();
            return Response.of()
                    .status(200)
                    .header("Content-Type", "application/json")
                    .body(jsonMapper.toString(new ShareLink(s.token(), s.displayName(), s.createdAt())))
                    .build();
        }
        final var name = input != null && input.displayName() != null && !input.displayName().isBlank()
                ? input.displayName().trim()
                : "Wishlist Katalog";
        final var saved = shareRepository.save(new UserShareEntity(null, userId, null, name, null));
        return Response.of()
                .status(201)
                .header("Content-Type", "application/json")
                .body(jsonMapper.toString(new ShareLink(saved.token(), saved.displayName(), saved.createdAt())))
                .build();
    }

    @HttpMatcher(methods = "DELETE", path = "/api/shares/wishlist", pathMatching = HttpMatcher.PathMatching.EXACT)
    public Response revokeShare(final Request request) {
        final var userIdOpt = authService.resolveUserId(request);
        if (userIdOpt.isEmpty()) {
            return unauthorized();
        }
        shareRepository.deleteByUserId(userIdOpt.get());
        return Response.of().status(204).build();
    }

    // === Public Anti-Spoiler endpoints (no OIDC auth required) ===

    @HttpMatcher(methods = "GET", path = "/api/public/wishlist/", pathMatching = HttpMatcher.PathMatching.STARTS_WITH)
    public Response getPublicWishlist(final Request request) {
        final var token = request.path().substring(PUBLIC_PREFIX.length());
        if (token.isBlank() || token.contains("/")) {
            return Response.of().status(404).build();
        }
        final var shareOpt = shareRepository.findByToken(token);
        if (shareOpt.isEmpty()) {
            return Response.of()
                    .status(404)
                    .header("Content-Type", "application/json")
                    .body("{\"error\":\"Lien de partage introuvable ou révoqué\"}")
                    .build();
        }
        final var share = shareOpt.get();
        final var booksById = bookRepository.findAll().stream()
                .collect(Collectors.toMap(BookEntity::id, Function.identity(), (a, b) -> a));
        final var items = new ArrayList<PublicWishlistItem>();
        for (final var w : wishlistRepository.findAllByUserId(share.userId())) {
            final var book = booksById.get(w.bookId());
            if (book != null) {
                final var isReserved = w.reservedBy() != null && !w.reservedBy().isBlank();
                items.add(new PublicWishlistItem(
                        w.id(),
                        book.toBook(),
                        isReserved,
                        isReserved ? w.reservedBy() : null));
            }
        }
        return Response.of()
                .status(200)
                .header("Content-Type", "application/json")
                .body(jsonMapper.toString(new PublicWishlistResponse(share.displayName(), items)))
                .build();
    }

    @HttpMatcher(methods = "POST", path = "/api/public/wishlist/", pathMatching = HttpMatcher.PathMatching.STARTS_WITH)
    public Response reserveItem(final Request request, final ReserveRequest body) {
        final var parts = request.path().substring(PUBLIC_PREFIX.length()).split("/");
        if (parts.length != 3 || !"reserve".equals(parts[1])) {
            return Response.of().status(404).build();
        }
        final var token = parts[0];
        final var wishlistId = parts[2];
        final var shareOpt = shareRepository.findByToken(token);
        if (shareOpt.isEmpty()) {
            return Response.of().status(404).header("Content-Type", "application/json")
                    .body("{\"error\":\"Lien de partage invalide\"}").build();
        }
        final var itemOpt = wishlistRepository.findById(wishlistId)
                .filter(w -> shareOpt.get().userId().equals(w.userId()));
        if (itemOpt.isEmpty()) {
            return Response.of().status(404).header("Content-Type", "application/json")
                    .body("{\"error\":\"Souhait introuvable\"}").build();
        }
        final var current = itemOpt.get();
        if (current.reservedBy() != null && !current.reservedBy().isBlank()) {
            return Response.of().status(409).header("Content-Type", "application/json")
                    .body("{\"error\":\"Ce cadeau est déjà réservé !\"}").build();
        }
        final var reserver = body != null && body.reservedBy() != null && !body.reservedBy().isBlank()
                ? body.reservedBy().trim()
                : "Un proche";
        wishlistRepository.update(new WishlistEntity(
                current.id(), current.userId(), current.bookId(),
                reserver, LocalDateTime.now(), current.addedAt()));
        return Response.of()
                .status(200)
                .header("Content-Type", "application/json")
                .body("{\"reserved\":true,\"reservedBy\":\"" + reserver.replace("\"", "") + "\"}")
                .build();
    }

    @HttpMatcher(methods = "DELETE", path = "/api/public/wishlist/", pathMatching = HttpMatcher.PathMatching.STARTS_WITH)
    public Response unreserveItem(final Request request) {
        final var parts = request.path().substring(PUBLIC_PREFIX.length()).split("/");
        if (parts.length != 3 || !"reserve".equals(parts[1])) {
            return Response.of().status(404).build();
        }
        final var token = parts[0];
        final var wishlistId = parts[2];
        final var shareOpt = shareRepository.findByToken(token);
        if (shareOpt.isEmpty()) {
            return Response.of().status(404).build();
        }
        final var itemOpt = wishlistRepository.findById(wishlistId)
                .filter(w -> shareOpt.get().userId().equals(w.userId()));
        if (itemOpt.isEmpty()) {
            return Response.of().status(404).build();
        }
        final var current = itemOpt.get();
        wishlistRepository.update(new WishlistEntity(
                current.id(), current.userId(), current.bookId(),
                null, null, current.addedAt()));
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
