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

package io.fuzzyforge.katalog.security;

import com.sun.net.httpserver.HttpServer;
import io.fuzzyforge.katalog.configuration.KatalogConfiguration;
import io.yupiik.fusion.json.internal.JsonMapperImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OidcAuthServiceTest {

    private HttpServer jwksServer;
    private KeyPair keyPair;
    private OidcAuthService authService;
    private String issuer;

    @BeforeEach
    void setUp() throws Exception {
        final var kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048);
        keyPair = kpg.generateKeyPair();
        final var pub = (RSAPublicKey) keyPair.getPublic();
        final var enc = Base64.getUrlEncoder().withoutPadding();
        final var n = enc.encodeToString(unsignedBytes(pub.getModulus().toByteArray()));
        final var e = enc.encodeToString(unsignedBytes(pub.getPublicExponent().toByteArray()));
        final var jwksJson = "{\"keys\":[{\"kty\":\"RSA\",\"kid\":\"test-key\",\"use\":\"sig\",\"alg\":\"RS256\",\"n\":\""
                + n + "\",\"e\":\"" + e + "\"}]}";

        jwksServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        jwksServer.createContext("/certs", ex -> {
            final byte[] bytes = jwksJson.getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders(200, bytes.length);
            try (var out = ex.getResponseBody()) {
                out.write(bytes);
            }
        });
        jwksServer.start();

        final var port = jwksServer.getAddress().getPort();
        issuer = "http://localhost:" + port + "/realms/katalog";
        final var config = new KatalogConfiguration(
                "", "", "", "", "", "", "", "", "",
                true, issuer, "http://127.0.0.1:" + port + "/certs", "katalog-web", "");
        authService = new OidcAuthService(config, new JsonMapperImpl(List.of(), c -> Optional.empty()));
    }

    @AfterEach
    void tearDown() {
        if (jwksServer != null) {
            jwksServer.stop(0);
        }
    }

    @Test
    void acceptsValidSignedJwt() throws Exception {
        final var jwt = signJwt("test-key", issuer, "user-42", Instant.now().plusSeconds(300).getEpochSecond());
        assertEquals(Optional.of("user-42"), authService.validateAndExtractSubject(jwt));
    }

    @Test
    void rejectsExpiredJwt() throws Exception {
        final var jwt = signJwt("test-key", issuer, "user-42", Instant.now().minusSeconds(60).getEpochSecond());
        assertTrue(authService.validateAndExtractSubject(jwt).isEmpty());
    }

    @Test
    void rejectsWrongIssuer() throws Exception {
        final var jwt = signJwt("test-key", "https://evil.example", "user-42", Instant.now().plusSeconds(300).getEpochSecond());
        assertTrue(authService.validateAndExtractSubject(jwt).isEmpty());
    }

    @Test
    void rejectsTamperedSignature() throws Exception {
        final var jwt = signJwt("test-key", issuer, "user-42", Instant.now().plusSeconds(300).getEpochSecond());
        final var tampered = jwt.substring(0, jwt.length() - 4) + "AAAA";
        assertTrue(authService.validateAndExtractSubject(tampered).isEmpty());
    }

    @Test
    void acceptsMatchingAudienceAndAzp() throws Exception {
        final var exp = Instant.now().plusSeconds(300).getEpochSecond();
        final var pocketIdJwt = signRawPayload("test-key",
                "{\"iss\":\"" + issuer + "\",\"sub\":\"user-42\",\"aud\":[\"katalog-web\"],\"exp\":" + exp + "}");
        assertEquals(Optional.of("user-42"), authService.validateAndExtractSubject(pocketIdJwt));

        final var keycloakJwt = signRawPayload("test-key",
                "{\"iss\":\"" + issuer + "\",\"sub\":\"user-42\",\"aud\":\"account\",\"azp\":\"katalog-web\",\"exp\":" + exp + "}");
        assertEquals(Optional.of("user-42"), authService.validateAndExtractSubject(keycloakJwt));
    }

    @Test
    void rejectsWrongAudience() throws Exception {
        final var exp = Instant.now().plusSeconds(300).getEpochSecond();
        final var otherAppJwt = signRawPayload("test-key",
                "{\"iss\":\"" + issuer + "\",\"sub\":\"user-42\",\"aud\":\"other-app\",\"exp\":" + exp + "}");
        assertTrue(authService.validateAndExtractSubject(otherAppJwt).isEmpty());
    }

    private String signJwt(final String kid, final String iss, final String sub, final long exp) throws Exception {
        return signRawPayload(kid, "{\"iss\":\"" + iss + "\",\"sub\":\"" + sub + "\",\"exp\":" + exp + "}");
    }

    private String signRawPayload(final String kid, final String rawPayload) throws Exception {
        final var enc = Base64.getUrlEncoder().withoutPadding();
        final var header = enc.encodeToString(("{\"alg\":\"RS256\",\"kid\":\"" + kid + "\"}").getBytes(StandardCharsets.UTF_8));
        final var payload = enc.encodeToString(rawPayload.getBytes(StandardCharsets.UTF_8));
        final var signingInput = header + "." + payload;
        final var sig = Signature.getInstance("SHA256withRSA");
        sig.initSign(keyPair.getPrivate());
        sig.update(signingInput.getBytes(StandardCharsets.US_ASCII));
        return signingInput + "." + enc.encodeToString(sig.sign());
    }

    private static byte[] unsignedBytes(final byte[] bytes) {
        if (bytes.length > 1 && bytes[0] == 0) {
            final var copy = new byte[bytes.length - 1];
            System.arraycopy(bytes, 1, copy, 0, copy.length);
            return copy;
        }
        return bytes;
    }
}
