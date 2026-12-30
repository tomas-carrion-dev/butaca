package com.butaca.core.payments;

import static com.butaca.core.programs.ButacaModule.PAYMENTS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.butaca.core.KafkaTestConfiguration;
import com.butaca.core.payments.application.PaymentProvider;
import com.butaca.core.payments.application.PaymentsProperties;
import com.butaca.core.payments.domain.Operation;
import com.butaca.core.payments.domain.PaymentResult;
import com.butaca.core.programs.Butaca;
import com.butaca.shared.OrderId;
import java.time.Clock;
import java.time.Duration;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.stream.Stream;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** The process stops between saving an attempt and calling, or after the call and before the answer is saved. */
@PaymentsTest
class StoppedProcessTest {

    /** Not the one of the context, which has another instance with the same groups. */
    private static final KafkaContainer KAFKA = KafkaTestConfiguration.newKafka();

    private static final Duration LIMIT = Duration.ofSeconds(20);

    @Autowired
    private PaymentsScenario scenario;

    @Autowired
    private ProviderSimulator simulator;

    @Autowired
    private PaymentProvider provider;

    @Autowired
    private PaymentsProperties properties;

    @Autowired
    @Qualifier("paymentsClock") private Clock clock;

    @BeforeAll
    static void startKafka() {
        // The call has a thread of its own. Awaitility would take its stop for a failure of the test
        Awaitility.doNotCatchUncaughtExceptionsByDefault();
        KAFKA.start();
    }

    @AfterAll
    static void stopKafka() {
        Awaitility.reset();
        KAFKA.stop();
    }

    /** One restart for the four operations. Their commands count as handled, so nobody sends them again. */
    @Test
    void anotherInstanceFinishesEachOperationOnce(@Autowired PostgreSQLContainer postgres) {
        Map<Operation, OrderId> stopped = new EnumMap<>(Operation.class);
        Map<Operation, OrderId> neverCalled = new EnumMap<>(Operation.class);
        for (Operation operation : Operation.values()) {
            stopped.put(operation, stopAfter(operation));
            neverCalled.put(operation, stopBefore(operation));
        }

        try (var restarted = Butaca.start(
                postgres,
                KAFKA,
                simulator,
                List.of(ReceivedResults.class),
                "--butaca.payments.reconciliation-interval=200ms")) {
            var received = restarted.bean(PAYMENTS, ReceivedResults.class);
            // The token is not saved, so this one can only end when it is certain that nobody will process it
            scenario.age(neverCalled.get(Operation.AUTHORIZE), properties.longestUncertainty());
            Stream.of(stopped, neverCalled)
                    .flatMap(orders -> orders.values().stream())
                    .forEach(scenario::makeDue);

            stopped.forEach((operation, order) -> assertEnds(
                    order, received, lastResultOf(operation), AmbiguousTimeoutTest.movementsAfter(operation)));
            neverCalled.forEach((operation, order) -> {
                boolean lost = operation == Operation.AUTHORIZE;
                assertEnds(
                        order,
                        received,
                        lost ? PaymentResult.UNAVAILABLE : lastResultOf(operation),
                        lost ? List.of() : AmbiguousTimeoutTest.movementsAfter(operation));
            });
        }
    }

    private static PaymentResult lastResultOf(Operation operation) {
        return List.of(AmbiguousTimeoutTest.resultsAfter(operation)).getLast();
    }

    private void assertEnds(OrderId order, ReceivedResults received, PaymentResult result, List<String> movements) {
        await().atMost(LIMIT).untilAsserted(() -> assertThat(received.of(order)).isNotEmpty());
        scenario.awaitNoMessageOf(order);
        assertThat(received.of(order))
                .extracting(ReceivedResults.Received::result)
                .containsExactly(result);
        assertThat(simulator.ledger(order)).isEqualTo(movements);
        scenario.assertChargedOnce(order);
    }

    /** It gives its turn back too: there are more failures than turns. */
    @Test
    void aFailedCheckIsTriedAgain() {
        var probe = (ProviderProbe) provider;
        var order = scenario.readyFor(Operation.CAPTURE, "tok_capture_lose_answer");
        scenario.send(order, Operation.CAPTURE);
        scenario.awaitAttempt(order, Operation.CAPTURE, "UNKNOWN");
        for (int failure = 0; failure <= PaymentsTest.MAX_CONCURRENT_CALLS; failure++) {
            probe.afterTheAnswerTo(Operation.CAPTURE, () -> {
                throw new IllegalStateException("Fails on purpose");
            });
            scenario.reconcile(order);
            assertThat(scenario.attempt(order, Operation.CAPTURE)).containsExactly("UNKNOWN");
        }

        scenario.reconcile(order);

        scenario.awaitResults(order, AmbiguousTimeoutTest.resultsAfter(Operation.CAPTURE));
        assertThat(simulator.ledger(order)).containsExactly("HOLD", "CHARGE");
        scenario.assertChargedOnce(order);
    }

    private OrderId stopAfter(Operation operation) {
        var order = scenario.readyFor(operation, PaymentsScenario.APPROVED);
        var probe = (ProviderProbe) provider;
        probe.stopAfter(operation);
        scenario.send(order, operation);
        await().atMost(LIMIT).until(probe::hasInterrupted);
        assertThat(simulator.ledger(order)).isEqualTo(AmbiguousTimeoutTest.movementsAfter(operation));
        assertThat(scenario.attempt(order, operation)).containsExactly("REQUESTED");
        scenario.awaitNoMessageOf(order);
        return order;
    }

    /** Between the two readings of the clock, the attempt is saved and its request has not left. */
    private OrderId stopBefore(Operation operation) {
        var order = scenario.readyFor(operation, PaymentsScenario.APPROVED);
        var before = simulator.ledger(order);
        var stopped = new CountDownLatch(1);
        ((PausableClock) clock).pauseBeforeSending(Duration.ZERO, () -> {
            stopped.countDown();
            throw new ProviderProbe.ProcessStopped();
        });
        scenario.send(order, operation);
        await().atMost(LIMIT).until(() -> stopped.getCount() == 0);
        assertThat(simulator.ledger(order)).isEqualTo(before);
        assertThat(scenario.attempt(order, operation)).containsExactly("REQUESTED");
        scenario.awaitNoMessageOf(order);
        return order;
    }
}
