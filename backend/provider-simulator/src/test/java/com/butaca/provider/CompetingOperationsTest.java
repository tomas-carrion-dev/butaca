package com.butaca.provider;

import static com.butaca.provider.PaymentScenario.readyTo;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

/** Different keys that want to move the same money. */
class CompetingOperationsTest {

    private final ProviderClient client = Simulator.client(Simulator.shared());

    @RepeatedTest(20)
    void twoCapturesChargeOnce() throws Exception {
        var payment = readyTo("capture", "tok_ok", client);

        assertThat(race(payment, "capture", "capture")).containsExactlyInAnyOrder("APPROVED", "ALREADY_CAPTURED");

        assertThat(client.movements(payment.reference())).containsExactly("HOLD", "CHARGE");
    }

    @RepeatedTest(20)
    void captureOrVoidWins() throws Exception {
        var payment = readyTo("capture", "tok_ok", client);

        var results = race(payment, "capture", "void");

        if (results.getFirst().equals("APPROVED")) {
            assertThat(results).containsExactly("APPROVED", "ALREADY_CAPTURED");
            assertThat(client.movements(payment.reference())).containsExactly("HOLD", "CHARGE");
        } else {
            assertThat(results).containsExactly("ALREADY_VOIDED", "APPROVED");
            assertThat(client.movements(payment.reference())).containsExactly("HOLD", "RELEASE");
        }
    }

    @RepeatedTest(20)
    void twoRefundsReturnTheMoneyOnce() throws Exception {
        var payment = readyTo("refund", "tok_ok", client);

        assertThat(race(payment, "refund", "refund")).containsExactlyInAnyOrder("APPROVED", "ALREADY_REFUNDED");

        assertThat(client.movements(payment.reference())).containsExactly("HOLD", "CHARGE", "REFUND");
    }

    /** A rejection is as definite as an approval: the key keeps it. */
    @Test
    void anImpossibleOperationIsDeclinedForGood() throws Exception {
        var payment = readyTo("refund", "tok_ok", client);
        var key = UUID.randomUUID();

        var declined = client.followUp("void", key, payment.authorization());

        assertThat(declined.result()).isEqualTo("ALREADY_CAPTURED");
        assertThat(client.find(key)).isEqualTo(declined);
        assertThat(client.followUp("void", key, payment.authorization())).isEqualTo(declined);
    }

    private List<String> race(PaymentScenario payment, String first, String second) throws Exception {
        return Race.run(List.of(send(payment, first), send(payment, second)));
    }

    private Callable<String> send(PaymentScenario payment, String operation) {
        return () -> client.followUp(operation, UUID.randomUUID(), payment.authorization())
                .result();
    }
}
