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

import io.fuzzyforge.katalog.model.MediaCollection;
import io.fuzzyforge.katalog.persistence.CollectionEntity;
import io.fuzzyforge.katalog.persistence.CollectionItemEntity;
import io.fuzzyforge.katalog.repository.CollectionRepository;
import io.fuzzyforge.katalog.security.OidcAuthService;
import io.yupiik.fusion.framework.api.scope.ApplicationScoped;
import io.yupiik.fusion.framework.build.api.http.HttpMatcher;
import io.yupiik.fusion.http.server.api.Request;
import io.yupiik.fusion.http.server.api.Response;
import io.yupiik.fusion.json.JsonMapper;

import java.util.List;
import java.util.stream.Collectors;

@ApplicationScoped
public class CollectionEndpoint {

    private static final String BASE = "/api/collections/";

    private final JsonMapper jsonMapper;
    private final CollectionRepository collectionRepository;
    private final OidcAuthService authService;

    public CollectionEndpoint(final JsonMapper jsonMapper,
                              final CollectionRepository collectionRepository,
                              final OidcAuthService authService) {
        this.jsonMapper = jsonMapper;
        this.collectionRepository = collectionRepository;
        this.authService = authService;
    }

    @HttpMatcher(methods = "GET", path = "/api/collections", pathMatching = HttpMatcher.PathMatching.EXACT)
    public Response findAll(final Request request) {
        final var userIdOpt = authService.resolveUserId(request);
        if (userIdOpt.isEmpty()) {
            return unauthorized();
        }
        final var userId = userIdOpt.get();
        final var bookIdsByCollection = collectionRepository.findAllItemsByUserId(userId)
                .stream()
                .collect(Collectors.groupingBy(
                        CollectionItemEntity::collectionId,
                        Collectors.mapping(CollectionItemEntity::bookId, Collectors.toList())));
        final var list = collectionRepository.findAllByUserId(userId)
                .stream()
                .map(c -> new MediaCollection(
                        c.id(), c.name(), c.description(), c.accentColor(),
                        bookIdsByCollection.getOrDefault(c.id(), List.of()), c.createdAt()))
                .toList();
        return Response.of()
                .status(200)
                .header("Content-Type", "application/json")
                .body(jsonMapper.toString(list))
                .build();
    }

    @HttpMatcher(methods = "POST", path = "/api/collections", pathMatching = HttpMatcher.PathMatching.EXACT)
    public Response create(final Request request, final MediaCollection input) {
        final var userIdOpt = authService.resolveUserId(request);
        if (userIdOpt.isEmpty()) {
            return unauthorized();
        }
        if (input == null || input.name() == null || input.name().isBlank()) {
            return Response.of()
                    .status(400)
                    .header("Content-Type", "application/json")
                    .body("{\"error\":\"Le nom de la collection est obligatoire\"}")
                    .build();
        }
        final var saved = collectionRepository.save(new CollectionEntity(
                null,
                userIdOpt.get(),
                input.name().trim(),
                input.description() != null && !input.description().isBlank() ? input.description().trim() : null,
                input.accentColor() != null && !input.accentColor().isBlank() ? input.accentColor().trim() : "violet",
                null));
        return Response.of()
                .status(201)
                .header("Content-Type", "application/json")
                .body(jsonMapper.toString(new MediaCollection(
                        saved.id(), saved.name(), saved.description(), saved.accentColor(), List.of(), saved.createdAt())))
                .build();
    }

    @HttpMatcher(methods = "POST", path = "/api/collections/", pathMatching = HttpMatcher.PathMatching.STARTS_WITH)
    public Response addItem(final Request request) {
        final var userIdOpt = authService.resolveUserId(request);
        if (userIdOpt.isEmpty()) {
            return unauthorized();
        }
        final var parts = request.path().substring(BASE.length()).split("/");
        if (parts.length != 3 || !"items".equals(parts[1])) {
            return Response.of().status(404).build();
        }
        final var collectionId = parts[0];
        final var bookId = parts[2];
        final var col = collectionRepository.findById(collectionId)
                .filter(c -> userIdOpt.get().equals(c.userId()));
        if (col.isEmpty()) {
            return Response.of().status(404).header("Content-Type", "application/json")
                    .body("{\"error\":\"Collection introuvable\"}").build();
        }
        collectionRepository.addItem(collectionId, bookId);
        return Response.of().status(204).build();
    }

    @HttpMatcher(methods = "DELETE", path = "/api/collections/", pathMatching = HttpMatcher.PathMatching.STARTS_WITH)
    public Response deleteOrRemoveItem(final Request request) {
        final var userIdOpt = authService.resolveUserId(request);
        if (userIdOpt.isEmpty()) {
            return unauthorized();
        }
        final var tail = request.path().substring(BASE.length());
        final var parts = tail.split("/");
        if (parts.length == 3 && "items".equals(parts[1])) {
            final var collectionId = parts[0];
            final var bookId = parts[2];
            final var col = collectionRepository.findById(collectionId)
                    .filter(c -> userIdOpt.get().equals(c.userId()));
            if (col.isEmpty()) {
                return Response.of().status(404).build();
            }
            collectionRepository.removeItem(collectionId, bookId);
            return Response.of().status(204).build();
        }
        if (parts.length == 1 && !parts[0].isBlank()) {
            collectionRepository.delete(userIdOpt.get(), parts[0]);
            return Response.of().status(204).build();
        }
        return Response.of().status(404).build();
    }

    private static Response unauthorized() {
        return Response.of()
                .status(401)
                .header("Content-Type", "application/json")
                .body("{\"error\":\"Authentification requise\"}")
                .build();
    }
}
