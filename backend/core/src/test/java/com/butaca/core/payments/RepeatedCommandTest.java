package com.butaca.core.payments;

import static com.butaca.core.payments.PaymentsScenario.APPROVED;
import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.core.booking.Race;
import com.butaca.core.payments.application.PaymentProvider;
import com.butaca.core.payments.application.ReconcileAttempts;
import com.butaca.core.payments.domain.Operation;
import com.butaca.core.payments.domain.PaymentResult;
import com.butaca.shared.OrderId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;

/** Messages are delivered at least once, and several instances reconcile at once. */
@PaymentsTest
class RepeatedCommandTest {

    private static final int THREADS = 8;

    @Autowired
    private PaymentsScenario scenario;

    @Autowired
    private ProviderSimulator simulator;

    @Autowired
    private PaymentProvider provider;

    @Autowired
    private ReconcileAttempts reconcileAttempts;

    @BeforeEach
    void reset() {
        probe().reset();
    }

    @ParameterizedTest
    @EnumSource
    void oneAfterAnother(Operation operation) {
        var order = scenario.readyFor(operation, APPROVED);
        for (int delivery = 0; delivery < 3; delivery++) {
            scenario.send(order, operation);
            scenario.awaitNoMessageOf(order);
        }

        checkItHappenedOnce(order, operation);
    }

    /** As when Kafka does not know that it was handled. */
    @ParameterizedTest
    @EnumSource
    void theSameMessageAgain(Operation operation) {
        var order = scenario.readyFor(operation, APPROVED);
        var command = PaymentsScenario.command(order, operation);
        for (int delivery = 0; delivery < 3; delivery++) {
            scenario.send(command);
            scenario.awaitNoMessageOf(order);
        }

        checkItHappenedOnce(order, operation);
    }

    @ParameterizedTest
    @EnumSource
    void allAtOnce(Operation operation) throws Exception {
        var order = scenario.readyFor(operation, APPROVED);

        Race.run(THREADS, () -> {
            scenario.send(order, operation);
            return true;
        });

        checkItHappenedOnce(order, operation);
    }

    @ParameterizedTest
    @EnumSource
    void severalReconciliationsAtOnce(Operation operation) throws Exception {
        String token = "tok_" + operation.name().toLowerCase(Locale.ROOT) + "_lose_answer";
        List<OrderId> orders = new ArrayList<>();
        for (int payment = 0; payment < 3; payment++) {
            var order = scenario.readyFor(operation, token);
            scenario.start(order, operation, token);
            orders.add(order);
        }
        orders.forEach(order -> scenario.awaitAttempt(order, operation, "UNKNOWN"));
        orders.forEach(scenario::makeDue);

        Race.run(THREADS, () -> {
            reconcileAttempts.reconcile();
            return true;
        });

        for (OrderId order : orders) {
            scenario.awaitResults(order, AmbiguousTimeoutTest.resultsAfter(operation));
            assertThat(simulator.ledger(order)).isEqualTo(AmbiguousTimeoutTest.movementsAfter(operation));
            scenario.assertChargedOnce(order);
            // The lost one and one check: each attempt was taken by only one of them
            var key = scenario.keyOf(order, operation);
            assertThat(probe().calls())
                    .filteredOn(call -> call.key().equals(key))
                    .hasSize(2);
        }
    }

    /** Two checks of the same attempt, as when one of them takes longer than the pause. */
    @ParameterizedTest
    @EnumSource
    void theSameAttemptCheckedTwiceAtOnce(Operation operation) throws Exception {
        String token = "tok_" + operation.name().toLowerCase(Locale.ROOT) + "_lose_answer";
        var order = scenario.readyFor(operation, token);
        scenario.start(order, operation, token);
        scenario.awaitAttempt(order, operation, "UNKNOWN");

        Race.run(THREADS, () -> {
            scenario.reconcile(order);
            return true;
        });

        scenario.awaitResults(order, AmbiguousTimeoutTest.resultsAfter(operation));
        assertThat(simulator.ledger(order)).isEqualTo(AmbiguousTimeoutTest.movementsAfter(operation));
        scenario.assertChargedOnce(order);
    }

    /** The reconciliation resolved the capture first, and the payment is already in the next operation. */
    @Test
    void aLateAnswerDoesNotEndTheNextOperation() {
        var order = scenario.readyFor(Operation.CAPTURE, "tok_refund_lose_answer");
        probe().afterTheAnswerTo(Operation.CAPTURE, () -> {
            scenario.reconcile(order);
            scenario.send(order, Operation.REFUND);
            scenario.awaitAttempt(order, Operation.REFUND, "UNKNOWN");
        });

        scenario.send(order, Operation.CAPTURE);
        scenario.awaitAttempt(order, Operation.REFUND, "UNKNOWN");

        scenario.awaitResults(order, PaymentResult.AUTHORIZED, PaymentResult.CAPTURED);
        scenario.reconcile(order);
        scenario.awaitResults(order, PaymentResult.AUTHORIZED, PaymentResult.CAPTURED, PaymentResult.REFUNDED);
        assertThat(simulator.ledger(order)).containsExactly("HOLD", "CHARGE", "REFUND");
        scenario.assertChargedOnce(order);
    }

    private void checkItHappenedOnce(OrderId order, Operation operation) {
        scenario.awaitResults(order, AmbiguousTimeoutTest.resultsAfter(operation));
        assertThat(simulator.ledger(order)).isEqualTo(AmbiguousTimeoutTest.movementsAfter(operation));
        scenario.assertChargedOnce(order);
        var key = scenario.keyOf(order, operation);
        assertThat(probe().calls()).filteredOn(call -> call.key().equals(key)).hasSize(1);
    }

    private ProviderProbe probe() {
        return (ProviderProbe) provider;
    }
}
