package com.butaca.core.payments;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.butaca.core.payments.application.PaymentProvider;
import com.butaca.core.payments.domain.Operation;
import com.butaca.shared.OrderId;
import java.time.Duration;
import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** The process stops after the provider did its work and before the answer is saved. */
@PaymentsTest
class StoppedProcessTest {

    private static final Duration LIMIT = Duration.ofSeconds(20);

    @Autowired
    private PaymentsScenario scenario;

    @Autowired
    private ProviderSimulator simulator;

    @Autowired
    private PaymentProvider provider;

    /** One restart for the four operations. The new instance also receives the unfinished commands again. */
    @Test
    void anotherInstanceFinishesEachOperationOnce(@Autowired PostgreSQLContainer postgres) {
        Map<Operation, OrderId> stopped = new EnumMap<>(Operation.class);
        for (Operation operation : Operation.values()) {
            stopped.put(operation, stopAfter(operation));
        }

        try (var restarted = RestartedCore.start(postgres, simulator)) {
            var received = restarted.getBean(ReceivedResults.class);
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
            });
        }
    }

    private OrderId stopAfter(Operation operation) {
        var order = scenario.readyFor(operation, PaymentsScenario.APPROVED);
        var probe = (ProviderProbe) provider;
        probe.stopAfter(operation);
        scenario.send(order, operation);
        await().atMost(LIMIT).until(probe::hasStopped);
        assertThat(simulator.ledger(order)).isEqualTo(AmbiguousTimeoutTest.movementsAfter(operation));
        assertThat(scenario.attempt(order, operation)).containsExactly("REQUESTED");
        return order;
    }
}
