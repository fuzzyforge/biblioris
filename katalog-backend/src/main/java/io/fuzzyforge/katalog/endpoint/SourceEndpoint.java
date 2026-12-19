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

import io.fuzzyforge.katalog.security.OidcAuthService;
import io.fuzzyforge.katalog.service.BookLookupService;
import io.yupiik.fusion.framework.api.scope.ApplicationScoped;
import io.yupiik.fusion.framework.build.api.http.HttpMatcher;
import io.yupiik.fusion.http.server.api.Request;
import io.yupiik.fusion.http.server.api.Response;
import io.yupiik.fusion.json.JsonMapper;

@ApplicationScoped
public class SourceEndpoint {

    private final JsonMapper jsonMapper;
    private final BookLookupService lookupService;
    private final OidcAuthService authService;

    public SourceEndpoint(final JsonMapper jsonMapper,
                          final BookLookupService lookupService,
                          final OidcAuthService authService) {
        this.jsonMapper = jsonMapper;
        this.lookupService = lookupService;
        this.authService = authService;
    }

    @HttpMatcher(methods = "GET", path = "/api/sources", pathMatching = HttpMatcher.PathMatching.EXACT)
    public Response listSources(final Request request) {
        if (authService.resolveUserId(request).isEmpty()) {
            return Response.of()
                    .status(401)
                    .header("Content-Type", "application/json")
                    .body("{\"error\":\"Authentification requise\"}")
                    .build();
        }
        return Response.of()
                .status(200)
                .header("Content-Type", "application/json")
                .body(jsonMapper.toString(lookupService.listActiveSources()))
                .build();
    }
}
