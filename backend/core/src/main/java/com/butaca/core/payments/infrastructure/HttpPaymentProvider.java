package com.butaca.core.payments.infrastructure;

import com.butaca.core.payments.application.PaymentProvider;
import com.butaca.core.payments.application.PaymentsProperties;
import com.butaca.core.payments.application.ProviderRequest;
import com.butaca.core.payments.application.ProviderRequest.Authorize;
import com.butaca.core.payments.application.ProviderRequest.FollowUp;
import com.butaca.core.payments.application.Purchase;
import com.butaca.core.payments.domain.ProviderAnswer;
import com.butaca.core.payments.domain.ProviderAnswer.Approved;
import com.butaca.core.payments.domain.ProviderAnswer.Declined;
import com.butaca.core.payments.domain.ProviderAnswer.Invalid;
import com.butaca.core.payments.domain.ProviderAnswer.NotSent;
import com.butaca.core.payments.domain.ProviderAnswer.Unexpected;
import com.butaca.core.payments.domain.ProviderAnswer.Unknown;
import java.io.IOException;
import java.net.ConnectException;
import java.net.http.HttpClient;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** The API of the provider, described in the README of the simulator. */
@Component
class HttpPaymentProvider implements PaymentProvider, AutoCloseable {

    private static final String KEY = "Idempotency-Key";

    /** Far more than an answer needs. */
    private static final int LONGEST_ANSWER_IN_BYTES = 16 * 1024;

    private final HttpClient http;
    private final RestClient client;
    private final JsonMapper json;

    HttpPaymentProvider(PaymentsProperties properties, JsonMapper json) {
        // This client never sends a POST again by itself. The one of HttpURLConnection does
        this.http = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(properties.connectTimeout())
                .build();
        var requests = new JdkClientHttpRequestFactory(http);
        requests.setReadTimeout(properties.readTimeout());
        this.client = RestClient.builder()
                .baseUrl(properties.providerUrl().toString())
                .requestFactory(requests)
                .build();
        this.json = json;
    }

    /** @param reference how we call this purchase */
    private record AuthorizationRequest(String reference, long amountMinorUnits, String currency, String paymentToken) {

        static AuthorizationRequest of(Purchase purchase) {
            return new AuthorizationRequest(
                    purchase.order().value().toString(),
                    purchase.amount().minorUnits(),
                    purchase.amount().currency().getCurrencyCode(),
                    purchase.paymentToken());
        }

        /** Leaves the token out, because Spring logs the requests at DEBUG. */
        @Override
        public String toString() {
            return "AuthorizationRequest[reference=%s, amountMinorUnits=%s, currency=%s]"
                    .formatted(reference, amountMinorUnits, currency);
        }
    }

    private enum Status {
        APPROVED,
        DECLINED
    }

    private record OperationAnswer(
            @Nullable UUID authorizationId, @Nullable Status status) {}

    @Override
    public ProviderAnswer send(ProviderRequest request) {
        try {
            return prepare(request).exchange((_, response) -> answerToRequest(response));
        } catch (ResourceAccessException e) {
            return e.getCause() instanceof ConnectException ? new NotSent() : new Unknown();
        }
    }

    @Override
    public Optional<ProviderAnswer> find(UUID key) {
        try {
            return client.get().uri("/v1/operations/{key}", key).exchange((_, response) -> answerToLookup(response));
        } catch (ResourceAccessException _) {
            // Not an error to hide: the caller sees that nothing is known yet
            return Optional.of(new Unknown());
        }
    }

    /** Spring calls it when the application stops. The calls in progress end first. */
    @Override
    public void close() {
        http.close();
    }

    private RestClient.RequestHeadersSpec<?> prepare(ProviderRequest request) {
        return switch (request) {
            case Authorize(var key, var purchase) ->
                client.post()
                        .uri("/v1/authorizations")
                        .header(KEY, key.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(AuthorizationRequest.of(purchase));
            case FollowUp(var key, var operation, var authorization) ->
                client.post()
                        .uri(
                                "/v1/authorizations/{authorization}/{operation}",
                                authorization,
                                operation.name().toLowerCase(Locale.ROOT))
                        .header(KEY, key.toString());
        };
    }

    private ProviderAnswer answerToRequest(ClientHttpResponse response) throws IOException {
        return response.getStatusCode().isSameCodeAs(HttpStatus.BAD_REQUEST) ? new Invalid() : answer(response);
    }

    private Optional<ProviderAnswer> answerToLookup(ClientHttpResponse response) throws IOException {
        return response.getStatusCode().isSameCodeAs(HttpStatus.NOT_FOUND)
                ? Optional.empty()
                : Optional.of(answer(response));
    }

    private ProviderAnswer answer(ClientHttpResponse response) throws IOException {
        HttpStatusCode status = response.getStatusCode();
        if (status.is5xxServerError()) {
            return new Unknown();
        }
        if (!status.is2xxSuccessful()) {
            return new Unexpected("the provider answered with the status " + status.value());
        }
        byte[] body = response.getBody().readNBytes(LONGEST_ANSWER_IN_BYTES + 1);
        return body.length > LONGEST_ANSWER_IN_BYTES
                ? new Unexpected("the provider sent an answer that is too long")
                : parse(body);
    }

    private ProviderAnswer parse(byte[] body) {
        try {
            var answer = json.readValue(body, OperationAnswer.class);
            if (answer != null && answer.status() == Status.DECLINED) {
                return new Declined();
            }
            if (answer != null && answer.status() == Status.APPROVED && answer.authorizationId() != null) {
                return new Approved(answer.authorizationId());
            }
        } catch (JacksonException _) {
            // The message of the exception can have part of the body, so it goes nowhere
        }
        return new Unexpected("the provider sent an answer that cannot be read");
    }
}
