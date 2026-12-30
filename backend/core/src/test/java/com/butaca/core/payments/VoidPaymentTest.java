package com.butaca.core.payments;

import static com.butaca.core.payments.PaymentsScenario.APPROVED;
import static com.butaca.core.payments.PaymentsScenario.newOrder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.butaca.core.booking.Race;
import com.butaca.core.payments.application.PaymentsProperties;
import com.butaca.core.payments.domain.Operation;
import com.butaca.core.payments.domain.PaymentResult;
import com.butaca.shared.OrderId;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Booking keeps the seats until the payment is voided, so every void must be answered. */
@PaymentsTest
class VoidPaymentTest {

    @Autowired
    private PaymentsScenario scenario;

    @Autowired
    private ProviderSimulator simulator;

    @Autowired
    private PaymentsProperties properties;

    @Autowired
    private ReceivedResults received;

    @Test
    void beforeTheAuthorizationArrives() {
        var order = newOrder();
        voidPayment(order);
        scenario.awaitResults(order, PaymentResult.VOIDED);

        scenario.authorize(order, APPROVED);

        scenario.awaitResults(order, PaymentResult.VOIDED);
        assertThat(simulator.ledger(order)).isEmpty();
        scenario.assertChargedOnce(order);
        assertThat(received.of(order))
                .extracting(message -> message.headers().correlationId())
                .containsExactly(PaymentsScenario.correlationOf(order));
    }

    @Test
    void whileTheAuthorizationIsUnresolvedAndThenApproved() {
        var order = unresolved("tok_authorize_lose_answer");

        scenario.reconcile(order);

        scenario.awaitResults(order, PaymentResult.VOIDED);
        assertThat(simulator.ledger(order)).containsExactly("HOLD", "RELEASE");
        scenario.assertChargedOnce(order);
    }

    @Test
    void whileTheAuthorizationIsUnresolvedAndThenNotProcessed() {
        var order = unresolved("tok_authorize_lose_request");

        scenario.age(order, properties.longestUncertainty());
        scenario.reconcile(order);

        scenario.awaitResults(order, PaymentResult.VOIDED);
        assertThat(simulator.ledger(order)).isEmpty();
        scenario.assertChargedOnce(order);
    }

    @Test
    void afterTheApproval() {
        var order = scenario.readyFor(Operation.VOID, APPROVED);

        voidPayment(order);

        scenario.awaitResults(order, PaymentResult.AUTHORIZED, PaymentResult.VOIDED);
        assertThat(simulator.ledger(order)).containsExactly("HOLD", "RELEASE");
        scenario.assertChargedOnce(order);
    }

    @Test
    void afterTheRejection() {
        var order = newOrder();
        scenario.authorize(order, "tok_authorize_decline");
        scenario.awaitResults(order, PaymentResult.DECLINED);

        voidPayment(order);

        scenario.awaitResults(order, PaymentResult.DECLINED, PaymentResult.VOIDED);
        assertThat(simulator.ledger(order)).isEmpty();
        scenario.assertChargedOnce(order);
    }

    @Test
    void afterTheProviderWasUnavailable() {
        var order = newOrder();
        scenario.authorize(order, "tok_authorize_lose_request");
        scenario.awaitAttempt(order, Operation.AUTHORIZE, "UNKNOWN");
        scenario.age(order, properties.longestUncertainty());
        scenario.reconcile(order);
        scenario.awaitResults(order, PaymentResult.UNAVAILABLE);

        voidPayment(order);

        scenario.awaitResults(order, PaymentResult.UNAVAILABLE, PaymentResult.VOIDED);
        assertThat(simulator.ledger(order)).isEmpty();
        scenario.assertChargedOnce(order);
    }

    @Test
    void afterTheCaptureFailed() {
        var order = scenario.readyFor(Operation.CAPTURE, "tok_capture_decline");
        scenario.send(order, Operation.CAPTURE);
        scenario.awaitResults(order, PaymentResult.AUTHORIZED, PaymentResult.CAPTURE_FAILED);

        voidPayment(order);

        scenario.awaitResults(order, PaymentResult.AUTHORIZED, PaymentResult.CAPTURE_FAILED, PaymentResult.VOIDED);
        assertThat(simulator.ledger(order)).containsExactly("HOLD", "RELEASE");
        scenario.assertChargedOnce(order);
    }

    /** Whatever arrives first, the void is answered once and no funds stay reserved. */
    @RepeatedTest(10)
    void atTheSameTimeAsTheAuthorization() throws Exception {
        var order = newOrder();

        Race.run(List.of(
                () -> {
                    scenario.authorize(order, APPROVED);
                    return true;
                },
                () -> {
                    voidPayment(order);
                    return true;
                }));

        // The last call can still be on its way when both commands are already handled
        await().atMost(Duration.ofSeconds(20))
                .until(() -> scenario.results(order).contains(PaymentResult.VOIDED));
        scenario.awaitNoMessageOf(order);
        assertThat(scenario.results(order))
                .isIn(
                        List.of(PaymentResult.VOIDED),
                        List.of(PaymentResult.AUTHORIZED, PaymentResult.VOIDED),
                        // Two listeners at once do not keep the order of the messages
                        List.of(PaymentResult.VOIDED, PaymentResult.AUTHORIZED));
        assertThat(simulator.ledger(order)).isIn(List.of(), List.of("HOLD", "RELEASE"));
        scenario.assertChargedOnce(order);
        assertThat(scenario.status(order)).containsExactly("VOIDED");
    }

    private OrderId unresolved(String token) {
        var order = newOrder();
        scenario.authorize(order, token);
        scenario.awaitAttempt(order, Operation.AUTHORIZE, "UNKNOWN");
        voidPayment(order);
        scenario.awaitResults(order);
        assertThat(scenario.status(order)).containsExactly("VOID_REQUESTED");
        return order;
    }

    private void voidPayment(OrderId order) {
        scenario.send(order, Operation.VOID);
    }
}
