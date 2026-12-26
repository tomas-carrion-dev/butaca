package com.butaca.core.payments;

import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.core.payments.application.PaymentProvider;
import com.butaca.core.payments.domain.Operation;
import com.butaca.core.payments.domain.PaymentResult;
import com.butaca.shared.OrderId;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

@PaymentsTest
class ProviderCallsTest {

    @Autowired
    private PaymentsScenario scenario;

    @Autowired
    private PaymentProvider provider;

    @Autowired
    private JdbcClient jdbc;

    @BeforeEach
    void reset() {
        probe().reset();
    }

    @Test
    void noTransactionIsOpenDuringACall() {
        var refunded = scenario.readyFor(Operation.REFUND, PaymentsScenario.APPROVED);
        scenario.send(refunded, Operation.REFUND);
        scenario.awaitResults(refunded, PaymentResult.AUTHORIZED, PaymentResult.CAPTURED, PaymentResult.REFUNDED);
        var voided = PaymentsScenario.newOrder();
        scenario.authorize(voided, "tok_authorize_lose_answer");
        scenario.awaitAttempt(voided, Operation.AUTHORIZE, "UNKNOWN");
        scenario.send(voided, Operation.VOID);
        scenario.awaitResults(voided);
        scenario.reconcile(voided);
        scenario.awaitResults(voided, PaymentResult.VOIDED);

        // Null is the lookup of the reconciliation
        assertThat(probe().calls())
                .extracting(ProviderProbe.Call::sent)
                .containsExactly(
                        Operation.AUTHORIZE,
                        Operation.CAPTURE,
                        Operation.REFUND,
                        Operation.AUTHORIZE,
                        null,
                        Operation.VOID);
        assertThat(probe().calls()).noneMatch(ProviderProbe.Call::insideTransaction);
    }

    @Test
    void neverMoreCallsAtOnceThanTheLimit() {
        List<OrderId> orders = Stream.generate(PaymentsScenario::newOrder)
                .limit(5L * PaymentsTest.MAX_CONCURRENT_CALLS)
                .toList();

        orders.forEach(order -> scenario.authorize(order, "tok_authorize_slow"));
        // Whoever waits for its turn has not saved its attempt yet, so its time has not started
        int saved = jdbc.sql("SELECT count(*) FROM payments.attempt WHERE status = 'REQUESTED'")
                .query(Integer.class)
                .single();

        assertThat(saved).isLessThanOrEqualTo(PaymentsTest.MAX_CONCURRENT_CALLS);
        orders.forEach(order -> scenario.awaitResults(order, PaymentResult.AUTHORIZED));
        assertThat(probe().mostAtOnce()).isEqualTo(PaymentsTest.MAX_CONCURRENT_CALLS);
    }

    private ProviderProbe probe() {
        return (ProviderProbe) provider;
    }
}
