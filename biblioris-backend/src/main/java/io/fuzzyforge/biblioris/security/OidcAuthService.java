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

package io.fuzzyforge.biblioris.security;

import io.fuzzyforge.biblioris.configuration.BibliorisConfiguration;
import io.yupiik.fusion.framework.api.scope.ApplicationScoped;
import io.yupiik.fusion.http.server.api.Request;
import io.yupiik.fusion.json.JsonMapper;

import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.RSAPublicKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

/**
 * Validation OIDC JWT (RS256) agnostique de l'IdP (Keycloak, Pocket ID, Authelia...) via JWKS.
 */
@ApplicationScoped
public class OidcAuthService {

    private static final Logger log = Logger.getLogger(OidcAuthService.class.getName());

    private final BibliorisConfiguration config;
    private final JsonMapper jsonMapper;
    private final HttpClient httpClient;
    private final Map<String, PublicKey> keyCache = new ConcurrentHashMap<>();

    public OidcAuthService(final BibliorisConfiguration config, final JsonMapper jsonMapper) {
        this.config = config;
        this.jsonMapper = jsonMapper;
        this.httpClient = HttpClient.newHttpClient();
    }

    public boolean isEnabled() {
        return config.oidcEnabled();
    }

    public Optional<String> resolveUserId(final Request request) {
        if (!config.oidcEnabled()) {
            final var header = request.header("X-User-Id");
            return Optional.of(header != null && !header.isBlank() ? header.trim() : "local");
        }
        final var auth = request.header("Authorization");
        if (auth == null || !auth.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return Optional.empty();
        }
        final var token = auth.substring(7).trim();
        return validateAndExtractSubject(token);
    }

    @SuppressWarnings("unchecked")
    public Optional<String> validateAndExtractSubject(final String jwt) {
        if (jwt == null || jwt.isBlank()) {
            return Optional.empty();
        }
        try {
            final String[] parts = jwt.split("\\.");
            if (parts.length != 3) {
                return Optional.empty();
            }
            final var decoder = Base64.getUrlDecoder();
            final var headerJson = new String(decoder.decode(parts[0]), StandardCharsets.UTF_8);
            final var payloadJson = new String(decoder.decode(parts[1]), StandardCharsets.UTF_8);
            final var signatureBytes = decoder.decode(parts[2]);

            final var header = (Map<String, Object>) jsonMapper.fromString(Object.class, headerJson);
            final var payload = (Map<String, Object>) jsonMapper.fromString(Object.class, payloadJson);

            final var alg = (String) header.get("alg");
            if (!"RS256".equals(alg)) {
                log.warning("Unsupported JWT alg: " + alg);
                return Optional.empty();
            }

            final var expObj = payload.get("exp");
            if (!(expObj instanceof Number expNum) || Instant.now().getEpochSecond() >= expNum.longValue()) {
                log.warning("JWT expired");
                return Optional.empty();
            }

            final var expectedIssuer = config.oidcIssuer();
            final var iss = (String) payload.get("iss");
            if (expectedIssuer != null && !expectedIssuer.isBlank() && !expectedIssuer.equals(iss)) {
                log.warning("JWT issuer mismatch: expected=" + expectedIssuer + ", actual=" + iss);
                return Optional.empty();
            }

            final var kid = (String) header.get("kid");
            final var key = findPublicKey(kid);
            if (key == null) {
                log.warning("No matching JWK found for kid=" + kid);
                return Optional.empty();
            }

            final var verifier = Signature.getInstance("SHA256withRSA");
            verifier.initVerify(key);
            verifier.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
            if (!verifier.verify(signatureBytes)) {
                log.warning("Invalid JWT signature");
                return Optional.empty();
            }

            final var sub = (String) payload.get("sub");
            return sub != null && !sub.isBlank() ? Optional.of(sub) : Optional.empty();
        } catch (final Exception e) {
            log.warning("JWT validation failed: " + e.getMessage());
            return Optional.empty();
        }
    }

    private PublicKey findPublicKey(final String kid) {
        if (kid != null && keyCache.containsKey(kid)) {
            return keyCache.get(kid);
        }
        refreshJwks();
        if (kid != null) {
            return keyCache.get(kid);
        }
        return keyCache.values().stream().findFirst().orElse(null);
    }

    @SuppressWarnings("unchecked")
    private void refreshJwks() {
        try {
            final var jwksUrl = resolveJwksUrl();
            if (jwksUrl == null || jwksUrl.isBlank()) {
                return;
            }
            final var req = HttpRequest.newBuilder().uri(URI.create(jwksUrl)).GET().build();
            final var resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) {
                log.warning("JWKS fetch failed with status " + resp.statusCode());
                return;
            }
            final var root = (Map<String, Object>) jsonMapper.fromString(Object.class, resp.body());
            final var keys = (List<Map<String, Object>>) root.get("keys");
            if (keys == null) {
                return;
            }
            final var decoder = Base64.getUrlDecoder();
            final var keyFactory = KeyFactory.getInstance("RSA");
            for (final var k : keys) {
                if (!"RSA".equals(k.get("kty"))) {
                    continue;
                }
                final var n = (String) k.get("n");
                final var e = (String) k.get("e");
                final var kid = (String) k.get("kid");
                if (n == null || e == null) {
                    continue;
                }
                final var spec = new RSAPublicKeySpec(
                        new BigInteger(1, decoder.decode(n)),
                        new BigInteger(1, decoder.decode(e)));
                final var pubKey = keyFactory.generatePublic(spec);
                keyCache.put(kid != null ? kid : "default", pubKey);
            }
        } catch (final Exception e) {
            log.warning("Failed to refresh JWKS: " + e.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    private String resolveJwksUrl() {
        if (config.oidcJwksUri() != null && !config.oidcJwksUri().isBlank()) {
            return config.oidcJwksUri();
        }
        if (config.oidcIssuer() == null || config.oidcIssuer().isBlank()) {
            return null;
        }
        try {
            final var base = config.oidcIssuer().endsWith("/")
                    ? config.oidcIssuer().substring(0, config.oidcIssuer().length() - 1)
                    : config.oidcIssuer();
            final var req = HttpRequest.newBuilder()
                    .uri(URI.create(base + "/.well-known/openid-configuration"))
                    .GET()
                    .build();
            final var resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() == 200) {
                final var doc = (Map<String, Object>) jsonMapper.fromString(Object.class, resp.body());
                return (String) doc.get("jwks_uri");
            }
        } catch (final Exception e) {
            log.warning("OIDC discovery failed: " + e.getMessage());
        }
        return null;
    }
}
