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
