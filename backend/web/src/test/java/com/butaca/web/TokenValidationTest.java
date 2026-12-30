package com.butaca.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.json.JsonMapper;

/** Sends real tokens to the real server. A small issuer with its own key takes the place of Keycloak. */
@SpringBootTest(classes = InventedService.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class TokenValidationTest {

    private static final String KEYS_PATH = "/realms/butaca/certs";
    private static final RSAKey KEY = newKey();
    private static final HttpServer ISSUER = startIssuer();
    private static final String ISSUER_URI =
            "http://localhost:" + ISSUER.getAddress().getPort() + "/realms/butaca";

    @LocalServerPort
    private int port;

    private final HttpClient client = HttpClient.newHttpClient();

    @DynamicPropertySource
    static void useTheIssuer(DynamicPropertyRegistry properties) {
        properties.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", () -> ISSUER_URI);
    }

    @AfterAll
    static void stopTheIssuer() {
        ISSUER.stop(0);
    }

    @AfterEach
    void closeTheClient() {
        client.close();
    }

    @Test
    void givesTheAccountOfAValidToken() throws Exception {
        var response = loansWith(signed(claims -> claims, KEY));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(InventedService.ACCOUNT);
    }

    /** Without the resolver, Spring would fill the account from the address. */
    @Test
    void ignoresAnAccountInTheAddress() throws Exception {
        var response =
                send("/loans?value=9c2d1b7a-3e4f-4a86-8b1e-2d7c9e5f7a02", "Bearer " + signed(claims -> claims, KEY));

        assertThat(response.body()).isEqualTo(InventedService.ACCOUNT);
    }

    @Test
    void readsTheRolesOfTheToken() throws Exception {
        assertProblem(403, loansWith(signed(claims -> claims.claim("realm_access", roles("organizer")), KEY)));
        assertProblem(403, loansWith(signed(claims -> claims.claim("realm_access", null), KEY)));
        assertProblem(403, loansWith(signed(claims -> claims.claim("realm_access", Map.of()), KEY)));
    }

    @Test
    void rejectsAnExpiredToken() throws Exception {
        // Older than the 60 seconds of clock difference that Spring accepts
        assertRejected(signed(claims -> claims.expirationTime(secondsFromNow(-120)), KEY));
    }

    @Test
    void rejectsATokenOfAnotherIssuer() throws Exception {
        assertRejected(signed(claims -> claims.issuer(ISSUER_URI + "-other"), KEY));
    }

    @Test
    void rejectsATokenForAnotherAudience() throws Exception {
        assertRejected(signed(claims -> claims.audience("account"), KEY));
        assertRejected(signed(claims -> claims.audience((String) null), KEY));
    }

    @Test
    void rejectsATokenWithoutSignature() throws Exception {
        assertRejected(new PlainJWT(validClaims().build()).serialize());
    }

    @Test
    void rejectsATokenSignedWithAnotherKey() throws Exception {
        assertRejected(signed(claims -> claims, newKey()));
    }

    /** The error page has no token of its own. Without its rule, this would be a 401. */
    @Test
    void keepsTheStatusOfARequestThatTheServerRejects() throws Exception {
        assertProblem(400, send("//books", ""));
    }

    /** We do not know whether the token is good, so the answer is not a 401. */
    @Test
    void doesNotBlameTheTokenWhenTheKeysCannotBeRead() throws Exception {
        ISSUER.removeContext(KEYS_PATH);
        try {
            var withAnUnknownKey = signed(
                    claims -> claims, new RSAKeyGenerator(2048).keyID("unknown").generate());

            assertProblem(500, loansWith(withAnUnknownKey));
        } finally {
            publishTheKeys(ISSUER);
        }
    }

    /** The requests that need the keys wait in line, so a long limit would add up. */
    @Test
    void doesNotWaitLongForTheKeys() throws Exception {
        var answered = new CountDownLatch(1);
        ISSUER.removeContext(KEYS_PATH);
        ISSUER.createContext(KEYS_PATH, exchange -> {
            try (exchange) {
                answered.await();
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
        });
        try {
            var withAnUnknownKey = signed(
                    claims -> claims, new RSAKeyGenerator(2048).keyID("slow").generate());

            assertProblem(500, loansWith(withAnUnknownKey));
        } finally {
            answered.countDown();
            ISSUER.removeContext(KEYS_PATH);
            publishTheKeys(ISSUER);
        }
    }

    private void assertRejected(String token) throws Exception {
        var response = loansWith(token);

        assertProblem(401, response);
        assertThat(response.headers().firstValue("WWW-Authenticate"))
                .hasValueSatisfying(value -> assertThat(value).contains("Bearer", "error=\"invalid_token\""));
        assertThat(response.body()).doesNotContain(token);
    }

    private static void assertProblem(int status, HttpResponse<String> response) {
        assertThat(response.statusCode()).isEqualTo(status);
        assertThat(response.headers().firstValue("Content-Type")).hasValue(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        assertThat(response.headers().allValues("X-Correlation-Id")).hasSize(1);
        var problem = JsonMapper.shared().readTree(response.body());
        assertThat(problem.path("status").asInt()).isEqualTo(status);
        assertThat(problem.path("title").asString()).isNotBlank();
        assertThat(response.body()).doesNotContain("\"type\"", "Exception");
    }

    private HttpResponse<String> loansWith(String token) throws Exception {
        return send("/loans", "Bearer " + token);
    }

    private HttpResponse<String> send(String path, String authorization) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(10));
        if (!authorization.isEmpty()) {
            request.header("Authorization", authorization);
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String signed(UnaryOperator<JWTClaimsSet.Builder> change, RSAKey key) throws Exception {
        var header =
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build();
        var token = new SignedJWT(header, change.apply(validClaims()).build());
        token.sign(new RSASSASigner(key));
        return token.serialize();
    }

    private static JWTClaimsSet.Builder validClaims() {
        return new JWTClaimsSet.Builder()
                .issuer(ISSUER_URI)
                .audience("butaca-api")
                .subject(InventedService.ACCOUNT)
                .issueTime(secondsFromNow(-200))
                .expirationTime(secondsFromNow(300))
                .claim("realm_access", roles("buyer"));
    }

    private static Map<String, Object> roles(String role) {
        return Map.of("roles", List.of(role));
    }

    private static Date secondsFromNow(long seconds) {
        return Date.from(Instant.now().plusSeconds(seconds));
    }

    private static RSAKey newKey() {
        try {
            return new RSAKeyGenerator(2048).keyID("test").generate();
        } catch (JOSEException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static HttpServer startIssuer() {
        try {
            var server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            String uri = "http://localhost:" + server.getAddress().getPort() + "/realms/butaca";
            answer(
                    server,
                    "/realms/butaca/.well-known/openid-configuration",
                    "{\"issuer\": \"" + uri + "\", \"jwks_uri\": \"" + uri + "/certs\"}");
            publishTheKeys(server);
            server.start();
            return server;
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static void publishTheKeys(HttpServer server) {
        answer(server, KEYS_PATH, new JWKSet(KEY.toPublicJWK()).toString());
    }

    private static void answer(HttpServer server, String path, String json) {
        server.createContext(path, exchange -> write(exchange, json.getBytes(StandardCharsets.UTF_8)));
    }

    private static void write(HttpExchange exchange, byte[] body) throws IOException {
        try (exchange) {
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
        }
    }
}
