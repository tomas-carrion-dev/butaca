package com.butaca.provider;

import static com.butaca.provider.PaymentScenario.newReference;
import static com.butaca.provider.PaymentScenario.readyTo;
import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.provider.ProviderClient.Answer;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The same key with another content is an error, and nothing changes. */
class ReusedKeyTest {

    private static final String REFERENCE = newReference();

    private final ProviderClient client = Simulator.client(Simulator.shared());
    private final UUID key = UUID.randomUUID();

    @ParameterizedTest
    @ValueSource(strings = {"""
                {"reference": "another", "amountMinorUnits": 150000, "currency": "ARS", "paymentToken": "tok_ok"}""", """
                {"reference": "REFERENCE", "amountMinorUnits": 150001, "currency": "ARS", "paymentToken": "tok_ok"}""", """
                {"reference": "REFERENCE", "amountMinorUnits": 150000, "currency": "USD", "paymentToken": "tok_ok"}""", """
                {"reference": "REFERENCE", "amountMinorUnits": 150000, "currency": "ARS",
                 "paymentToken": "tok_capture_slow"}""", """
                {"reference": "REFERENCE", "amountMinorUnits": 150000, "currency": "ARS",
                 "paymentToken": "tok_authorize_lose_answer"}"""})
    void inAnotherAuthorization(String json) throws Exception {
        String reference = newReference();
        var original = client.authorize(key, reference, "tok_ok");

        assertReused(client.authorizeWith(key, json.replace("REFERENCE", reference)));

        assertThat(client.find(key)).isEqualTo(original);
        assertThat(client.movements(reference)).containsExactly("HOLD");
    }

    @Test
    void inAnotherOperationOrPayment() throws Exception {
        var payment = readyTo("capture", "tok_ok", client);
        var other = readyTo("capture", "tok_ok", client);
        var original = payment.send(client, key);

        assertReused(client.followUp("refund", key, payment.authorization()));
        assertReused(client.followUp("capture", key, other.authorization()));
        assertReused(client.followUp("capture", key, UUID.randomUUID()));
        assertReused(client.authorize(key, REFERENCE, "tok_ok"));

        assertThat(client.find(key)).isEqualTo(original);
        assertThat(client.movements(payment.reference())).isEqualTo(List.of("HOLD", "CHARGE"));
        assertThat(client.movements(other.reference())).isEqualTo(List.of("HOLD"));
        assertThat(client.movements(REFERENCE)).isEmpty();
    }

    @Test
    void inASlowOperation() throws Exception {
        client.authorize(key, newReference(), "tok_ok");

        assertReused(client.authorize(key, newReference(), "tok_authorize_slow"));
    }

    private static void assertReused(Answer answer) {
        assertThat(answer.status()).isEqualTo(422);
        assertThat(answer.problem()).isEqualTo("/problems/idempotency-key-reused");
    }
}
