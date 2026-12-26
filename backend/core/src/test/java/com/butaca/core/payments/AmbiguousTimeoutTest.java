package com.butaca.core.payments;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.butaca.core.payments.application.PaymentsProperties;
import com.butaca.core.payments.domain.Operation;
import com.butaca.core.payments.domain.PaymentResult;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;

/** The provider does not answer. Its ledger is the witness of what really happened. */
@PaymentsTest
class AmbiguousTimeoutTest {

    @Autowired
    private PaymentsScenario scenario;

    @Autowired
    private ProviderSimulator simulator;

    @Autowired
    private PaymentsProperties properties;

    @ParameterizedTest
    @EnumSource
    void aLostAnswerIsFound(Operation operation) {
        String token = token(operation, "lose_answer");
        var order = scenario.readyFor(operation, token);
        scenario.start(order, operation, token);
        scenario.awaitAttempt(order, operation, "UNKNOWN");
        assertThat(scenario.results(order)).isEqualTo(resultsBefore(operation));

        scenario.reconcile(order);

        scenario.awaitResults(order, resultsAfter(operation));
        assertThat(simulator.ledger(order)).isEqualTo(movementsAfter(operation));
        scenario.assertChargedOnce(order);
    }

    @ParameterizedTest
    @EnumSource(mode = EnumSource.Mode.EXCLUDE, names = "AUTHORIZE")
    void aLostRequestIsSentAgain(Operation operation) {
        String token = token(operation, "lose_request");
        var order = scenario.readyFor(operation, token);
        scenario.start(order, operation, token);
        scenario.awaitAttempt(order, operation, "UNKNOWN");

        scenario.reconcile(order);

        scenario.awaitResults(order, resultsAfter(operation));
        assertThat(simulator.ledger(order)).isEqualTo(movementsAfter(operation));
        scenario.assertChargedOnce(order);
    }

    /** The token is not saved, so an authorization is never sent again. */
    @ParameterizedTest
    @EnumSource(names = "AUTHORIZE")
    void aLostAuthorizationIsUnavailable(Operation operation) {
        String token = token(operation, "lose_request");
        var order = PaymentsScenario.newOrder();
        scenario.authorize(order, token);
        scenario.awaitAttempt(order, operation, "UNKNOWN");

        scenario.age(order, properties.longestUncertainty());
        scenario.reconcile(order);

        scenario.awaitResults(order, PaymentResult.UNAVAILABLE);
        assertThat(simulator.ledger(order)).isEmpty();
        scenario.assertChargedOnce(order);
    }

    /** The first check comes before the provider processes the request, and the second one after. */
    @ParameterizedTest
    @EnumSource
    void aLateRequestCountsOnce(Operation operation) {
        String token = token(operation, "late");
        var order = scenario.readyFor(operation, token);
        scenario.start(order, operation, token);
        scenario.awaitAttempt(order, operation, "UNKNOWN");

        scenario.reconcile(order);
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(simulator.ledger(order)).isEqualTo(movementsAfter(operation)));
        scenario.reconcile(order);

        scenario.awaitResults(order, resultsAfter(operation));
        assertThat(simulator.ledger(order)).isEqualTo(movementsAfter(operation));
        scenario.assertChargedOnce(order);
    }

    private static String token(Operation operation, String behaviour) {
        return "tok_" + operation.name().toLowerCase(Locale.ROOT) + "_" + behaviour;
    }

    private static List<PaymentResult> resultsBefore(Operation operation) {
        return switch (operation) {
            case AUTHORIZE -> List.of();
            case CAPTURE, VOID -> List.of(PaymentResult.AUTHORIZED);
            case REFUND -> List.of(PaymentResult.AUTHORIZED, PaymentResult.CAPTURED);
        };
    }

    static PaymentResult[] resultsAfter(Operation operation) {
        var all = new ArrayList<>(resultsBefore(operation));
        all.add(
                switch (operation) {
                    case AUTHORIZE -> PaymentResult.AUTHORIZED;
                    case CAPTURE -> PaymentResult.CAPTURED;
                    case VOID -> PaymentResult.VOIDED;
                    case REFUND -> PaymentResult.REFUNDED;
                });
        return all.toArray(PaymentResult[]::new);
    }

    static List<String> movementsAfter(Operation operation) {
        return switch (operation) {
            case AUTHORIZE -> List.of("HOLD");
            case CAPTURE -> List.of("HOLD", "CHARGE");
            case VOID -> List.of("HOLD", "RELEASE");
            case REFUND -> List.of("HOLD", "CHARGE", "REFUND");
        };
    }
}
