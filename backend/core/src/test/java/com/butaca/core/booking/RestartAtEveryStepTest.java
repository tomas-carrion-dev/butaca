package com.butaca.core.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.butaca.core.KafkaTestConfiguration;
import com.butaca.core.booking.MessageFaults.Hold;
import com.butaca.core.booking.WholePurchase.Purchase;
import com.butaca.core.payments.PaymentsTest;
import com.butaca.core.payments.ProviderSimulator;
import com.butaca.core.programs.Butaca;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Invariants 2 and 3: the process stops in every state that is not final, and the order still finishes once. */
@PaymentsTest
class RestartAtEveryStepTest {

    /** Not the one of the context, which has another instance with the same group. */
    private static final KafkaContainer KAFKA = KafkaTestConfiguration.newKafka();

    @Autowired
    private PostgreSQLContainer postgres;

    @Autowired
    private ProviderSimulator simulator;

    @BeforeAll
    static void startKafka() {
        KAFKA.start();
    }

    @AfterAll
    static void stopKafka() {
        KAFKA.stop();
    }

    /**
     * One stop with an order at each step. The listeners never notice it, so nothing is marked as failed. What goes
     * through Kafka is held before it leaves: its group handles one message at a time.
     */
    @Test
    void everyOrderFinishesInTheNextProcess() {
        Map<PurchaseStep, Purchase> stopped = stopAtEveryStep();

        try (var restarted = Butaca.start(
                postgres,
                KAFKA,
                simulator,
                WholePurchase.TEST_BEANS,
                "--butaca.payments.reconciliation-interval=200ms")) {
            var purchases = new WholePurchase(restarted, simulator);
            stopped.forEach((step, purchase) -> purchases.assertEndsAs(purchase, step.end()));
        }
    }

    private Map<PurchaseStep, Purchase> stopAtEveryStep() {
        Map<PurchaseStep, Purchase> stopped = new EnumMap<>(PurchaseStep.class);
        List<Hold> holds = new ArrayList<>();
        try (var first = Butaca.start(
                postgres,
                KAFKA,
                simulator,
                WholePurchase.TEST_BEANS,
                // Each stopped listener keeps the connection of its transaction
                "--spring.datasource.hikari.maximum-pool-size=30",
                "--butaca.payments.read-timeout=1s",
                "--butaca.payments.reconciliation-interval=1h",
                "--butaca.events.resubmission-interval=1h")) {
            var purchases = new WholePurchase(first, simulator);
            for (PurchaseStep step : PurchaseStep.values()) {
                var hold = first.bean(step.publisher(), MessageFaults.class).holdNextOnItsWay(step.message());
                holds.add(hold);
                var purchase = purchases.buy(step);
                await().atMost(Duration.ofSeconds(20)).until(() -> hold.size() == 1);
                assertThat(purchases.statusOf(purchase)).isEqualTo(step.statusBefore());
                stopped.put(step, purchase);
            }
        } finally {
            holds.forEach(Hold::stopProcess);
        }
        return stopped;
    }
}
