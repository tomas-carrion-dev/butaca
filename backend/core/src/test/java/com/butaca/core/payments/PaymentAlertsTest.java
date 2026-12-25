package com.butaca.core.payments;

import static com.butaca.core.payments.PaymentsScenario.APPROVED;
import static com.butaca.core.payments.PaymentsScenario.newOrder;
import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.core.payments.application.PaymentsProperties;
import com.butaca.core.payments.domain.Operation;
import com.butaca.core.payments.domain.PaymentResult;
import com.butaca.shared.OrderId;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** What a person must know, and only once. */
@PaymentsTest
@ExtendWith(OutputCaptureExtension.class)
class PaymentAlertsTest {

    private static final List<String> PAYMENTS_LOGGERS = List.of("FulfilCommand", "RecordAnswer", "TakeStep");

    @Autowired
    private PaymentsScenario scenario;

    @Autowired
    private ProviderSimulator simulator;

    @Autowired
    private PaymentsProperties properties;

    @Autowired
    @Qualifier("paymentsClock") private Clock clock;

    @Test
    void anOldUnresolvedAttemptIsReportedOnceAndNeverClosed(CapturedOutput output) {
        var order = scenario.readyFor(Operation.CAPTURE, "tok_capture_lose_answer");
        scenario.send(order, Operation.CAPTURE);
        scenario.awaitAttempt(order, Operation.CAPTURE, "UNKNOWN");
        simulator.stop();
        try {
            scenario.reconcile(order);
            assertThat(errorsAbout(order, output)).isZero();

            scenario.age(order, properties.alertAfter());
            scenario.reconcile(order);
            scenario.reconcile(order);
        } finally {
            simulator.startAgain();
        }

        assertThat(errorsAbout(order, output)).isOne();
        assertThat(output.getAll())
                .contains(scenario.keyOf(order, Operation.CAPTURE).toString());
        assertThat(scenario.attempt(order, Operation.CAPTURE)).containsExactly("UNKNOWN");
    }

    @ParameterizedTest
    @EnumSource(names = {"VOID", "REFUND"})
    void aRejectedReturnIsReportedOnceAndStaysUnresolved(Operation operation, CapturedOutput output) {
        String token = "tok_" + operation.name().toLowerCase(Locale.ROOT) + "_decline";
        var order = scenario.readyFor(operation, token);
        var before = scenario.results(order);
        scenario.send(order, operation);
        scenario.awaitAttempt(order, operation, "UNKNOWN");

        scenario.reconcile(order);

        assertThat(errorsAbout(order, output)).isOne();
        assertThat(scenario.attempt(order, operation)).containsExactly("UNKNOWN");
        scenario.awaitResults(order, before.toArray(PaymentResult[]::new));
    }

    @ParameterizedTest
    @EnumSource(names = {"CAPTURE", "REFUND"})
    void aCommandWithoutPaymentIsRejected(Operation operation, CapturedOutput output) {
        var order = newOrder();

        scenario.send(order, operation);

        scenario.awaitResults(order);
        assertThat(errorsAbout(order, output)).isOne();
        assertThat(scenario.status(order)).isEmpty();
    }

    @Test
    void aRefundWithoutCaptureIsRejected(CapturedOutput output) {
        var order = scenario.readyFor(Operation.CAPTURE, APPROVED);

        scenario.send(order, Operation.REFUND);

        scenario.awaitResults(order, PaymentResult.AUTHORIZED);
        assertThat(errorsAbout(order, output)).isOne();
        assertThat(simulator.ledger(order)).containsExactly("HOLD");
    }

    /** The process stops for longer than the deadline between the last look at the clock and the call. */
    @Test
    void fundsReservedAfterEndingAsNotProcessedAreReported(CapturedOutput output) {
        var order = newOrder();
        ((PausableClock) clock).pauseBeforeSending(Duration.ZERO, () -> {
            scenario.age(order, properties.longestUncertainty());
            scenario.reconcile(order);
        });

        scenario.authorize(order, APPROVED);

        scenario.awaitResults(order, PaymentResult.UNAVAILABLE);
        assertThat(simulator.ledger(order)).containsExactly("HOLD");
        assertThat(errorsAbout(order, output)).isOne();
    }

    /** Without the ones of Booking, which does not know the orders of these tests. */
    private static long errorsAbout(OrderId order, CapturedOutput output) {
        return output.getAll()
                .lines()
                .filter(line -> line.contains(" ERROR ")
                        && PAYMENTS_LOGGERS.stream().anyMatch(line::contains)
                        && line.contains("order " + order.value())
                        && line.contains("Correlation id " + PaymentsScenario.correlationOf(order)))
                .count();
    }
}
