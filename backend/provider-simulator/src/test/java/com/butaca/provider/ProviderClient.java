package com.butaca.provider;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** What a merchant would write: HTTP, JSON and a time limit. It uses no type of the simulator. */
final class ProviderClient {

    static final Duration PATIENT = Duration.ofSeconds(20);

    private static final JsonMapper JSON = new JsonMapper();
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    private final String address;
    private final Duration timeout;

    ProviderClient(String address) {
        this(address, PATIENT);
    }

    private ProviderClient(String address, Duration timeout) {
        this.address = address;
        this.timeout = timeout;
    }

    ProviderClient withTimeout(Duration shorter) {
        return new ProviderClient(address, shorter);
    }

    record Answer(int status, JsonNode body) {

        UUID authorizationId() {
            return UUID.fromString(body.get("authorizationId").asString());
        }

        /** APPROVED, or the reason of the rejection. */
        String result() {
            assertThat(status).as(body.toString()).isEqualTo(200);
            String result = body.get("status").asString();
            assertThat(body.has("reason")).isEqualTo(result.equals("DECLINED"));
            return body.has("reason") ? body.get("reason").asString() : result;
        }

        String problem() {
            return body.get("type").asString();
        }
    }

    Answer authorize(UUID key, String reference, String token) throws Exception {
        return authorizeWith(key, """
                {"reference": "%s", "amountMinorUnits": 150000, "currency": "ARS", "paymentToken": "%s"}
                """.formatted(reference, token));
    }

    Answer authorizeWith(UUID key, String json) throws Exception {
        return send(post("/v1/authorizations", json)
                .header("Content-Type", "application/json")
                .header("Idempotency-Key", key.toString()));
    }

    /** @param operation the last part of the path: capture, void or refund */
    Answer followUp(String operation, UUID key, UUID authorization) throws Exception {
        return send(post("/v1/authorizations/" + authorization + "/" + operation, "")
                .header("Idempotency-Key", key.toString()));
    }

    Answer find(UUID key) throws Exception {
        return get("/v1/operations/" + key);
    }

    /** The types of the movements of a reference, in order. */
    List<String> movements(String reference) throws Exception {
        return get("/v1/ledger?reference=" + reference)
                .body()
                .get("items")
                .valueStream()
                .map(entry -> entry.get("type").asString())
                .toList();
    }

    Answer get(String path) throws Exception {
        return send(HttpRequest.newBuilder(URI.create(address + path)));
    }

    boolean getsNoAnswer(Request request) throws Exception {
        try {
            request.send(this);
            return false;
        } catch (HttpTimeoutException _) {
            return true;
        }
    }

    interface Request {
        Answer send(ProviderClient client) throws Exception;
    }

    private HttpRequest.Builder post(String path, String body) {
        return HttpRequest.newBuilder(URI.create(address + path)).POST(BodyPublishers.ofString(body));
    }

    private Answer send(HttpRequest.Builder request) throws Exception {
        HttpResponse<String> response = HTTP.send(request.timeout(timeout).build(), BodyHandlers.ofString());
        return new Answer(response.statusCode(), JSON.readTree(response.body()));
    }
}
