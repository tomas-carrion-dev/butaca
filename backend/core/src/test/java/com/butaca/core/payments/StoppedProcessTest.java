package com.butaca.core.payments;

import static com.butaca.core.programs.ButacaModule.PAYMENTS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.butaca.core.KafkaTestConfiguration;
import com.butaca.core.payments.application.PaymentProvider;
import com.butaca.core.payments.domain.Operation;
import com.butaca.core.programs.Butaca;
import com.butaca.shared.OrderId;
import java.time.Duration;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** The process stops after the provider did its work and before the answer is saved. */
@PaymentsTest
class StoppedProcessTest {

    /** The context of the test has none. */
    private static final KafkaContainer KAFKA = KafkaTestConfiguration.newKafka();

    private static final Duration LIMIT = Duration.ofSeconds(20);

    @Autowired
    private PaymentsScenario scenario;

    @Autowired
    private ProviderSimulator simulator;

    @Autowired
    private PaymentProvider provider;

    @BeforeAll
    static void startKafka() {
        KAFKA.start();
    }

    @AfterAll
    static void stopKafka() {
        KAFKA.stop();
    }

    /** One restart for the four operations. The new instance also receives the unfinished commands again. */
    @Test
    void anotherInstanceFinishesEachOperationOnce(@Autowired PostgreSQLContainer postgres) {
        Map<Operation, OrderId> stopped = new EnumMap<>(Operation.class);
        for (Operation operation : Operation.values()) {
            stopped.put(operation, stopAfter(operation));
        }

        try (var restarted = Butaca.start(
                postgres,
                KAFKA,
                simulator,
                List.of(ReceivedResults.class),
                "--butaca.payments.reconciliation-interval=200ms")) {
            var received = restarted.bean(PAYMENTS, ReceivedResults.class);
            stopped.values().forEach(scenario::makeDue);
            stopped.forEach((operation, order) -> {
                var expected = AmbiguousTimeoutTest.resultsAfter(operation);
                await().atMost(LIMIT)
                        .untilAsserted(() -> assertThat(received.of(order)).isNotEmpty());
                scenario.awaitNoMessageOf(order);
                assertThat(received.of(order))
                        .extracting(ReceivedResults.Received::result)
                        .containsExactly(expected[expected.length - 1]);
                assertThat(simulator.ledger(order)).isEqualTo(AmbiguousTimeoutTest.movementsAfter(operation));
                scenario.assertChargedOnce(order);
            });
        }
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
        return order;
    }
}
