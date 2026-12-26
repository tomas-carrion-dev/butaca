package com.butaca.core.payments.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.core.payments.application.PaymentsProperties;
import com.butaca.core.payments.application.ProviderRequest;
import com.butaca.core.payments.application.ProviderRequest.Authorize;
import com.butaca.core.payments.application.ProviderRequest.FollowUp;
import com.butaca.core.payments.application.Purchase;
import com.butaca.core.payments.domain.Operation;
import com.butaca.core.payments.domain.ProviderAnswer.Approved;
import com.butaca.core.payments.domain.ProviderAnswer.Declined;
import com.butaca.core.payments.domain.ProviderAnswer.Invalid;
import com.butaca.core.payments.domain.ProviderAnswer.NotSent;
import com.butaca.core.payments.domain.ProviderAnswer.Unexpected;
import com.butaca.core.payments.domain.ProviderAnswer.Unknown;
import com.butaca.shared.Money;
import com.butaca.shared.OrderId;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

/** The answers that the simulator never gives. */
class HttpPaymentProviderTest {

    private static final UUID KEY = new UUID(0, 1);
    private static final UUID AUTHORIZATION = new UUID(0, 2);
    private static final ProviderRequest CAPTURE = new FollowUp(KEY, Operation.CAPTURE, AUTHORIZATION);
    private static final int CUT = -1;
    private static final int SILENCE = -2;

    private final List<String> requests = new CopyOnWriteArrayList<>();
    private HttpServer server;
    private HttpPaymentProvider provider;
    private volatile int status = 200;
    private volatile String body = "";

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", this::handle);
        server.start();
        provider = new HttpPaymentProvider(properties(), JsonMapper.shared());
    }

    @AfterEach
    void stop() {
        provider.close();
        server.stop(0);
    }

    private void handle(HttpExchange exchange) throws IOException {
        requests.add("%s %s %s %s"
                .formatted(
                        exchange.getRequestMethod(),
                        exchange.getRequestURI(),
                        exchange.getRequestHeaders().getFirst("Idempotency-Key"),
                        new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)));
        if (status == CUT) {
            exchange.close();
        } else if (status != SILENCE) {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        }
    }

    private PaymentsProperties properties() {
        var time = Duration.ofMillis(500);
        return new PaymentsProperties(
                URI.create("http://localhost:" + server.getAddress().getPort()),
                time,
                time,
                1,
                time,
                time,
                time,
                time,
                time);
    }

    @Test
    void sendsTheKeyAndTheContent() {
        body = """
                {"operationId": "%s", "authorizationId": "%s", "status": "APPROVED", "new": 1}""".formatted(KEY, AUTHORIZATION);
        var purchase = new Purchase(new OrderId(AUTHORIZATION), new Money(4500, Currency.getInstance("EUR")), "tok_ok");

        assertThat(provider.send(new Authorize(KEY, purchase))).isEqualTo(new Approved(AUTHORIZATION));
        assertThat(provider.send(CAPTURE)).isEqualTo(new Approved(AUTHORIZATION));
        assertThat(provider.find(KEY)).contains(new Approved(AUTHORIZATION));

        assertThat(requests).hasSize(3);
        assertThat(requests.getFirst())
                .startsWith("POST /v1/authorizations " + KEY)
                .contains(
                        "\"reference\":\"" + AUTHORIZATION + "\"",
                        "\"amountMinorUnits\":4500",
                        "\"currency\":\"EUR\"",
                        "\"paymentToken\":\"tok_ok\"");
        assertThat(requests.get(1)).startsWith("POST /v1/authorizations/" + AUTHORIZATION + "/capture " + KEY);
        assertThat(requests.getLast()).startsWith("GET /v1/operations/" + KEY);
    }

    @Test
    void aRejectionNeedsNothingElse() {
        body = "{\"status\": \"DECLINED\"}";

        assertThat(provider.send(CAPTURE)).isEqualTo(new Declined());
        assertThat(provider.find(KEY)).contains(new Declined());
    }

    /** One request each time: whoever repeats it is the reconciliation. */
    @ParameterizedTest
    @ValueSource(ints = {500, 503, CUT, SILENCE})
    void withoutAnAnswerNothingIsKnown(int failure) {
        status = failure;

        assertThat(provider.send(CAPTURE)).isEqualTo(new Unknown());
        assertThat(requests).hasSize(1);
        assertThat(provider.find(KEY)).contains(new Unknown());
    }

    @Test
    void aRefusedConnectionMeansThatOnlyARequestWasNotSent() {
        server.stop(0);

        assertThat(provider.send(CAPTURE)).isEqualTo(new NotSent());
        assertThat(provider.find(KEY)).contains(new Unknown());
    }

    @Test
    void theSameStatusMeansSomethingElseInALookup() {
        status = 400;
        assertThat(provider.send(CAPTURE)).isEqualTo(new Invalid());
        assertThat(provider.find(KEY)).containsInstanceOf(Unexpected.class);

        status = 404;
        assertThat(provider.send(CAPTURE)).isInstanceOf(Unexpected.class);
        assertThat(provider.find(KEY)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(ints = {302, 401, 422, 429})
    void anotherStatusIsUnexpected(int other) {
        status = other;

        assertThat(provider.send(CAPTURE)).isEqualTo(new Unexpected("the provider answered with the status " + other));
    }

    @Test
    void anAnswerThatIsTooLongIsNotRead() {
        body = "{\"status\": \"DECLINED\"}" + " ".repeat(16 * 1024);

        assertThat(provider.send(CAPTURE)).isEqualTo(new Unexpected("the provider sent an answer that is too long"));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "",
                "null",
                "{}",
                "<html>",
                "{\"status\": \"APPROVED\"}",
                "{\"status\": \"PENDING\"}",
                "{\"status\": \"APPROVED\", \"authorizationId\": \"x\"}"
            })
    void anAnswerThatCannotBeReadIsUnexpected(String unreadable) {
        body = unreadable;

        assertThat(provider.send(CAPTURE)).isInstanceOf(Unexpected.class);
    }
}
