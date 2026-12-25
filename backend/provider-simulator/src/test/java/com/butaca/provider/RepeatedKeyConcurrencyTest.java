package com.butaca.provider;

import static com.butaca.provider.PaymentScenario.readyTo;
import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.provider.ProviderClient.Answer;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.FieldSource;

/** Invariant 2, on the side of the provider: a repeated key moves the money once. */
class RepeatedKeyConcurrencyTest {

    private static final int REQUESTS = 16;
    private static final int ROUNDS = 10;
    private static final String[] OPERATIONS = PaymentScenario.OPERATIONS;

    private final ProviderClient client = Simulator.client(Simulator.shared());

    @ParameterizedTest
    @FieldSource("OPERATIONS")
    void oneMovementAndOneAnswer(String operation) throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            var payment = readyTo(operation, "tok_ok", client);
            var key = UUID.randomUUID();
            Callable<Answer> request = () -> payment.send(client, key);

            List<Answer> answers = Race.run(Collections.nCopies(REQUESTS, request));

            assertThat(answers.getFirst().result()).isEqualTo("APPROVED");
            assertThat(answers).hasSize(REQUESTS).containsOnly(answers.getFirst());
            assertThat(client.movements(payment.reference())).isEqualTo(payment.after());
        }
    }
}
