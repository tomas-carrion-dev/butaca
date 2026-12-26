package com.butaca.core.payments;

import static com.butaca.core.payments.PaymentsScenario.APPROVED;
import static com.butaca.core.payments.PaymentsScenario.newOrder;
import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.core.payments.application.PaymentProvider;
import com.butaca.core.payments.application.PaymentsProperties;
import com.butaca.core.payments.domain.Operation;
import com.butaca.core.payments.domain.PaymentResult;
import java.time.Clock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;

/** When it is certain that the provider did not process an authorization, and when it is not. */
@PaymentsTest
class NotProcessedTest {

    @Autowired
    private PaymentsScenario scenario;

    @Autowired
    private ProviderSimulator simulator;

    @Autowired
    private PaymentsProperties properties;

    @Autowired
    private PaymentProvider provider;

    @Autowired
    @Qualifier("paymentsClock") private Clock clock;

    @BeforeEach
    void reset() {
        ((ProviderProbe) provider).reset();
    }

    /** The time of the provider alone is not enough: the request may have left some time after it was saved. */
    @Test
    void anEarlyNotFoundResolvesNothing() {
        var order = newOrder();
        scenario.authorize(order, "tok_authorize_lose_request");
        scenario.awaitAttempt(order, Operation.AUTHORIZE, "UNKNOWN");

        scenario.reconcile(order);
        assertThat(scenario.attempt(order, Operation.AUTHORIZE)).containsExactly("UNKNOWN");
        scenario.age(order, properties.maxProcessingTime());
        scenario.reconcile(order);

        assertThat(scenario.attempt(order, Operation.AUTHORIZE)).containsExactly("UNKNOWN");
        scenario.awaitResults(order);
    }

    @Test
    void aDelayedRequestIsNeverSentAfterItWasTakenAsNotProcessed() {
        var order = newOrder();
        ((PausableClock) clock).pauseBeforeSending(properties.longestUncertainty(), () -> {
            scenario.age(order, properties.longestUncertainty());
            scenario.reconcile(order);
            assertThat(scenario.attempt(order, Operation.AUTHORIZE)).containsExactly("NOT_PROCESSED");
        });

        scenario.authorize(order, APPROVED);

        scenario.awaitResults(order, PaymentResult.UNAVAILABLE);
        assertThat(((ProviderProbe) provider).calls())
                .extracting(ProviderProbe.Call::sent)
                .containsOnlyNulls();
        assertThat(simulator.ledger(order)).isEmpty();
        scenario.assertChargedOnce(order);
    }

    /** The API accepts any text of up to 200 characters, and the provider does not. */
    @ParameterizedTest
    @ValueSource(strings = {"tok con espacios", "tok_ñandú", "tok_unknown"})
    void aTokenThatTheProviderDoesNotAcceptIsDeclined(String token) {
        var order = newOrder();

        scenario.authorize(order, token);

        scenario.awaitResults(order, PaymentResult.DECLINED);
        assertThat(simulator.ledger(order)).isEmpty();
        scenario.assertChargedOnce(order);
    }

    @Test
    void aLongTokenIsDeclined() {
        var order = newOrder();

        scenario.authorize(order, "t".repeat(200));

        scenario.awaitResults(order, PaymentResult.DECLINED);
    }
}
