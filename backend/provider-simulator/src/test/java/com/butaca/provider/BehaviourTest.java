package com.butaca.provider;

import static com.butaca.provider.PaymentScenario.readyTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.FieldSource;

/** Each behaviour in each operation, seen from outside: the answer, the lookup by key and the ledger. */
class BehaviourTest {

    /** Shorter than the slow answer and the late processing of the configuration. */
    private static final Duration IMPATIENT = Duration.ofMillis(500);

    private static final String[] OPERATIONS = PaymentScenario.OPERATIONS;

    private final ProviderClient client = Simulator.client(Simulator.shared());
    private final ProviderClient impatient = client.withTimeout(IMPATIENT);
    private final UUID key = UUID.randomUUID();

    @ParameterizedTest
    @FieldSource("OPERATIONS")
    void approves(String operation) throws Exception {
        var payment = readyTo(operation, "tok_ok", client);

        var answer = payment.send(client, key);

        assertThat(answer.result()).isEqualTo("APPROVED");
        assertThat(client.find(key)).isEqualTo(answer);
        assertThat(client.movements(payment.reference())).isEqualTo(payment.after());
    }

    @ParameterizedTest
    @FieldSource("OPERATIONS")
    void declines(String operation) throws Exception {
        var payment = readyTo(operation, token(operation, "decline"), client);

        var answer = payment.send(client, key);

        assertThat(answer.result()).isEqualTo("DECLINED_BY_ISSUER");
        assertThat(client.find(key)).isEqualTo(answer);
        assertThat(client.movements(payment.reference())).isEqualTo(payment.before());
    }

    @ParameterizedTest
    @FieldSource("OPERATIONS")
    void answersSlowly(String operation) throws Exception {
        var payment = readyTo(operation, token(operation, "slow"), client);

        assertThat(impatient.getsNoAnswer(payment.with(key))).isTrue();

        var processed = client.find(key);
        assertThat(processed.result()).isEqualTo("APPROVED");
        assertThat(client.movements(payment.reference())).isEqualTo(payment.after());
        // The same key is slow again, and a client that waits gets the answer
        assertThat(impatient.getsNoAnswer(payment.with(key))).isTrue();
        assertThat(payment.send(client, key)).isEqualTo(processed);
        assertThat(client.movements(payment.reference())).isEqualTo(payment.after());
    }

    @ParameterizedTest
    @FieldSource("OPERATIONS")
    void processesLate(String operation) throws Exception {
        var payment = readyTo(operation, token(operation, "late"), client);

        assertThat(impatient.getsNoAnswer(payment.with(key))).isTrue();

        assertThat(client.find(key).status()).isEqualTo(404);
        assertThat(client.movements(payment.reference())).isEqualTo(payment.before());
        await().atMost(Duration.ofSeconds(10)).until(() -> client.find(key).status() == 200);
        assertThat(client.movements(payment.reference())).isEqualTo(payment.after());
        assertThat(payment.send(client, key)).isEqualTo(client.find(key));
        assertThat(client.movements(payment.reference())).isEqualTo(payment.after());
    }

    @ParameterizedTest
    @FieldSource("OPERATIONS")
    void losesTheAnswer(String operation) throws Exception {
        var payment = readyTo(operation, token(operation, "lose_answer"), client);

        assertThat(impatient.getsNoAnswer(payment.with(key))).isTrue();

        var processed = client.find(key);
        assertThat(processed.result()).isEqualTo("APPROVED");
        assertThat(client.movements(payment.reference())).isEqualTo(payment.after());
        assertThat(payment.send(client, key)).isEqualTo(processed);
        assertThat(client.movements(payment.reference())).isEqualTo(payment.after());
    }

    @ParameterizedTest
    @FieldSource("OPERATIONS")
    void losesTheRequest(String operation) throws Exception {
        var payment = readyTo(operation, token(operation, "lose_request"), client);

        assertThat(impatient.getsNoAnswer(payment.with(key))).isTrue();

        assertThat(client.find(key).status()).isEqualTo(404);
        assertThat(client.movements(payment.reference())).isEqualTo(payment.before());
        var second = payment.send(client, key);
        assertThat(second.result()).isEqualTo("APPROVED");
        assertThat(client.find(key)).isEqualTo(second);
        assertThat(client.movements(payment.reference())).isEqualTo(payment.after());
    }

    /** The second request is processed at once, so the late one finds the key used. */
    @Test
    void aRetryOvertakesTheLateRequest() throws Exception {
        var payment = readyTo("capture", "tok_capture_late", client);
        var other = readyTo("capture", "tok_capture_late", client);
        var otherKey = UUID.randomUUID();
        assertThat(impatient.getsNoAnswer(payment.with(key))).isTrue();
        assertThat(impatient.getsNoAnswer(other.with(otherKey))).isTrue();

        var retry = payment.send(client, key);

        assertThat(retry.result()).isEqualTo("APPROVED");
        // Sent after the first one, so once it is processed the first one was too
        await().atMost(Duration.ofSeconds(10)).until(() -> client.find(otherKey).status() == 200);
        assertThat(client.find(key)).isEqualTo(retry);
        assertThat(client.movements(payment.reference())).containsExactly("HOLD", "CHARGE");
    }

    @Test
    void declinesAnUnknownToken() throws Exception {
        var payment = readyTo("authorize", "tok_authorize_explode", client);

        var answer = payment.send(client, key);

        assertThat(answer.result()).isEqualTo("UNKNOWN_TOKEN");
        assertThat(client.followUp("capture", UUID.randomUUID(), answer.authorizationId())
                        .result())
                .isEqualTo("NOT_AUTHORIZED");
        assertThat(client.movements(payment.reference())).isEmpty();
    }

    private static String token(String operation, String behaviour) {
        return "tok_" + operation + "_" + behaviour;
    }
}
