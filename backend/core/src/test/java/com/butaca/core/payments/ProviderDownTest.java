package com.butaca.core.payments;

import static com.butaca.core.payments.PaymentsScenario.APPROVED;
import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.core.payments.application.PaymentsProperties;
import com.butaca.core.payments.domain.Operation;
import com.butaca.core.payments.domain.PaymentResult;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@PaymentsTest
class ProviderDownTest {

    @Autowired
    private PaymentsScenario scenario;

    @Autowired
    private ProviderSimulator simulator;

    @Autowired
    private PaymentsProperties properties;

    /** In one test, because it restarts the simulator that the other tests use. */
    @Test
    void anAuthorizationEndsAndTheRestWaits() {
        var unavailable = PaymentsScenario.newOrder();
        var captured = scenario.readyFor(Operation.CAPTURE, APPROVED);
        var unresolved = PaymentsScenario.newOrder();
        scenario.authorize(unresolved, "tok_authorize_lose_answer");
        scenario.awaitAttempt(unresolved, Operation.AUTHORIZE, "UNKNOWN");

        simulator.stop();
        try {
            scenario.authorize(unavailable, APPROVED);
            scenario.awaitResults(unavailable, PaymentResult.UNAVAILABLE);

            scenario.send(captured, Operation.CAPTURE);
            scenario.awaitAttempt(captured, Operation.CAPTURE, "UNKNOWN");
            scenario.reconcile(captured);
            scenario.awaitResults(captured, PaymentResult.AUTHORIZED);

            // The lookup did not leave, which says nothing about the authorization
            scenario.age(unresolved, properties.longestUncertainty());
            scenario.reconcile(unresolved);
            scenario.awaitResults(unresolved);
            assertThat(scenario.attempt(unresolved, Operation.AUTHORIZE)).containsExactly("UNKNOWN");
        } finally {
            simulator.startAgain();
        }

        scenario.reconcile(captured);
        scenario.awaitResults(captured, PaymentResult.AUTHORIZED, PaymentResult.CAPTURED);
        scenario.reconcile(unresolved);
        scenario.awaitResults(unresolved, PaymentResult.AUTHORIZED);
        assertThat(simulator.ledger(captured)).containsExactly("HOLD", "CHARGE");
        assertThat(simulator.ledger(unresolved)).containsExactly("HOLD");
        assertThat(simulator.ledger(unavailable)).isEmpty();
        List.of(captured, unresolved, unavailable).forEach(scenario::assertChargedOnce);
    }
}
