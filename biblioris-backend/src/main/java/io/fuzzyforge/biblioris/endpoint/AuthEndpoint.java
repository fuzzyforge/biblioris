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

import io.fuzzyforge.biblioris.configuration.BibliorisConfiguration;
import io.yupiik.fusion.framework.api.scope.ApplicationScoped;
import io.yupiik.fusion.framework.build.api.http.HttpMatcher;
import io.yupiik.fusion.framework.build.api.json.JsonModel;
import io.yupiik.fusion.http.server.api.Request;
import io.yupiik.fusion.http.server.api.Response;
import io.yupiik.fusion.json.JsonMapper;

@ApplicationScoped
public class AuthEndpoint {

    private final BibliorisConfiguration config;
    private final JsonMapper jsonMapper;

    public AuthEndpoint(final BibliorisConfiguration config, final JsonMapper jsonMapper) {
        this.config = config;
        this.jsonMapper = jsonMapper;
    }

    @HttpMatcher(methods = "GET", path = "/api/auth/config", pathMatching = HttpMatcher.PathMatching.EXACT)
    public Response config(final Request request) {
        final var body = new AuthConfig(config.oidcEnabled(), config.oidcIssuer(), config.oidcClientId());
        return Response.of()
                .status(200)
                .header("Content-Type", "application/json")
                .body(jsonMapper.toString(body))
                .build();
    }

    @JsonModel
    public record AuthConfig(boolean enabled, String issuer, String clientId) {}
}
