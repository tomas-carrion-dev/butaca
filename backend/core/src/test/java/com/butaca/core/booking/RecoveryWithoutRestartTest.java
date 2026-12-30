package com.butaca.core.booking;

import static com.butaca.core.programs.ButacaModule.PAYMENTS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.butaca.contracts.payments.PaymentAuthorized;
import com.butaca.contracts.payments.PaymentDeclined;
import com.butaca.contracts.payments.PaymentUnavailable;
import com.butaca.contracts.payments.PaymentVoided;
import com.butaca.core.KafkaTestConfiguration;
import com.butaca.core.booking.MessageFaults.Moment;
import com.butaca.core.booking.WholePurchase.Purchase;
import com.butaca.core.payments.PaymentsTest;
import com.butaca.core.payments.ProviderSimulator;
import com.butaca.core.programs.Butaca;
import com.butaca.core.programs.ButacaModule;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Invariants 2, 3 and 5 with the jobs running, in an instance of the application that every test uses.
 * Its jobs run often and the provider has less time, so the tests do not wait for long.
 */
@PaymentsTest
@ExtendWith(OutputCaptureExtension.class)
class RecoveryWithoutRestartTest {

    private static final Duration LIMIT = Duration.ofSeconds(30);
    private static final Set<Class<?>> AUTHORIZATION_RESULTS =
            Set.of(PaymentAuthorized.class, PaymentDeclined.class, PaymentUnavailable.class);
    private static final int PURCHASES_OF_EACH_BUYER = 6;

    private static final KafkaContainer KAFKA = KafkaTestConfiguration.newKafka();

    private static Butaca butaca;

    @Autowired
    private PostgreSQLContainer postgres;

    @Autowired
    private ProviderSimulator simulator;

    @BeforeAll
    static void start(@Autowired PostgreSQLContainer postgres, @Autowired ProviderSimulator simulator) {
        KAFKA.start();
        butaca = startInstance(postgres, simulator);
    }

    @AfterAll
    static void stop() {
        if (butaca != null) {
            butaca.close();
        }
        KAFKA.stop();
    }

    /** A test that fails must not leave its faults to the next one. */
    @AfterEach
    void forgetFaults() {
        butaca.programs()
                .forEach(program ->
                        program.application().getBean(MessageFaults.class).clear());
    }

    private static Butaca startInstance(PostgreSQLContainer postgres, ProviderSimulator simulator) {
        return Butaca.start(
                postgres,
                KAFKA,
                simulator,
                WholePurchase.TEST_BEANS,
                "--spring.datasource.hikari.maximum-pool-size=20",
                "--butaca.payments.read-timeout=1s",
                "--butaca.payments.dispatch-margin=1s",
                // Longer than what the simulator takes to process late
                "--butaca.payments.max-processing-time=3s",
                "--butaca.payments.reconciliation-interval=200ms",
                "--butaca.booking.deadline-interval=100ms",
                "--butaca.booking.stuck-interval=100ms",
                "--butaca.events.resubmission-interval=100ms",
                "--butaca.events.shortest-wait=50ms",
                "--butaca.messaging.shortest-wait=50ms");
    }

    private WholePurchase purchases() {
        return new WholePurchase(butaca, simulator);
    }

    /** Of the messages that this module handles or sends. */
    private static MessageFaults faults(ButacaModule module) {
        return butaca.bean(module, MessageFaults.class);
    }

    @ParameterizedTest
    @EnumSource
    void everyListenerFailsOnceAndTheOrderFinishes(Moment moment) {
        var purchases = purchases();
        Map<PurchaseStep, Purchase> bought = new EnumMap<>(PurchaseStep.class);
        for (PurchaseStep step : PurchaseStep.values()) {
            faults(step.handler()).failNext(step.message(), moment);
            bought.put(step, purchases.buy(step));
            await().atMost(LIMIT).until(faults(step.handler())::allHappened);
        }

        bought.forEach((step, purchase) -> purchases.assertEndsAs(purchase, step.end()));
    }

    /** A slow listener, or a slow send, looks like a stopped one. Then its message is delivered again while it goes on. */
    @Test
    void everyMessageCanBeDeliveredAgainWhileItIsHandled() {
        var purchases = purchases();
        Map<PurchaseStep, Purchase> bought = new EnumMap<>(PurchaseStep.class);
        for (PurchaseStep step : PurchaseStep.values()) {
            var hold = faults(step.publisher()).holdNextOnItsWay(step.message());
            try {
                var purchase = purchases.buy(step);
                await().atMost(LIMIT).until(() -> hold.size() == 1);
                bought.put(step, purchase);

                assertThat(markAsFailed(purchase, step)).isOne();

                purchases.awaitNoPublication(purchase, step.message());
            } finally {
                hold.release();
            }
        }

        bought.forEach((step, purchase) -> purchases.assertEndsAs(purchase, step.end()));
    }

    private int markAsFailed(Purchase purchase, PurchaseStep step) {
        return butaca.databases()
                .of(step.publisher())
                .sql("""
                        UPDATE events.event_publication SET status = 'FAILED'
                        WHERE event_type = ? AND strpos(serialized_event, ?) > 0
                        """)
                .params(step.message().getName(), purchase.order().value().toString())
                .update();
    }

    /** The deadline passes before Booking knows the result, whatever the provider does with the request. */
    @Test
    void anOverdueOrderKeepsItsPlacesUntilNothingCanBeCharged() {
        var purchases = purchases();
        var results = faults(PAYMENTS).holdAllOnTheirWay(AUTHORIZATION_RESULTS);
        var voided = faults(PAYMENTS).holdAllOnTheirWay(Set.of(PaymentVoided.class));
        try {
            var all = Stream.of(
                            "ok",
                            "authorize_decline",
                            "authorize_slow",
                            "authorize_late",
                            "authorize_lose_answer",
                            "authorize_lose_request",
                            "void_lose_answer")
                    .map(behaviour -> buyOverdue(purchases, "tok_" + behaviour))
                    .toList();
            all.forEach(purchase -> purchases.awaitStatus(purchase, "VOIDING DEADLINE_PASSED"));
            results.release();
            all.forEach(purchases::assertPlacesAreKept);

            await().atMost(LIMIT).until(() -> voided.size() == all.size());
            all.forEach(purchases::assertPlacesAreKept);

            voided.release();
            all.forEach(purchase -> purchases.assertEndsAs(purchase, "CANCELLED DEADLINE_PASSED"));
        } finally {
            results.release();
            voided.release();
        }
    }

    private static Purchase buyOverdue(WholePurchase purchases, String token) {
        var purchase = purchases.buy(token);
        purchases.endDeadline(purchase);
        return purchase;
    }

    /** One authorization never leaves, and another one cannot be voided until the provider is back. */
    @Test
    void anOverdueOrderWaitsForAProviderThatIsDown(CapturedOutput output) {
        var purchases = purchases();
        var results = faults(PAYMENTS).holdAllOnTheirWay(AUTHORIZATION_RESULTS);
        try {
            var authorized = purchases.buy("tok_ok");
            await().atMost(LIMIT).until(() -> results.size() == 1);
            Purchase neverSent;
            simulator.stop();
            try {
                neverSent = purchases.buy("tok_ok");
                await().atMost(LIMIT).until(() -> results.size() == 2);
                purchases.endDeadline(authorized);
                purchases.endDeadline(neverSent);

                purchases.awaitStatus(neverSent, "CANCELLED DEADLINE_PASSED");
                purchases.awaitStatus(authorized, "VOIDING DEADLINE_PASSED");
                purchases.makeStuck(authorized);
                await().atMost(LIMIT).until(() -> reportsOf(authorized, output) == 1);
                purchases.assertPlacesAreKept(authorized);
            } finally {
                simulator.startAgain();
            }

            results.release();
            purchases.assertEndsAs(neverSent, "CANCELLED DEADLINE_PASSED");
            purchases.assertEndsAs(authorized, "CANCELLED DEADLINE_PASSED");
            assertThat(reportsOf(authorized, output)).isOne();
        } finally {
            results.release();
        }
    }

    private static long reportsOf(Purchase purchase, CapturedOutput output) {
        return output.getAll()
                .lines()
                .filter(line -> line.contains(" ERROR ") && line.contains("has been VOIDING"))
                .filter(line -> line.contains(purchase.order().value().toString()))
                .count();
    }

    /** Both look for the same orders, attempts and failed messages. */
    @Test
    void twoInstancesNeverRepeatAnEffect() throws Exception {
        long seed = new Random().nextLong();
        System.out.println("RecoveryWithoutRestartTest seed: " + seed);
        try (var other = startInstance(postgres, simulator)) {
            List<Callable<List<Purchase>>> buyers = new ArrayList<>();
            for (var instance : List.of(butaca, other)) {
                failOnceEverywhere(instance);
                for (int buyer = 0; buyer < 3; buyer++) {
                    var random = new Random(seed + buyers.size());
                    buyers.add(() -> buyMany(new WholePurchase(instance, simulator), random));
                }
            }

            var bought = Race.run(buyers).stream().flatMap(List::stream).toList();

            var purchases = purchases();
            bought.forEach(purchases::assertEnds);
        }
    }

    private static void failOnceEverywhere(Butaca instance) {
        for (PurchaseStep step : PurchaseStep.values()) {
            instance.bean(step.handler(), MessageFaults.class)
                    .failNext(step.message(), step.ordinal() % 2 == 0 ? Moment.BEFORE : Moment.AFTER);
        }
    }

    private static List<Purchase> buyMany(WholePurchase purchases, Random random) {
        var tokens = List.of(
                "tok_ok",
                "tok_authorize_decline",
                "tok_authorize_slow",
                "tok_authorize_lose_answer",
                "tok_capture_decline",
                "tok_capture_lose_answer",
                "tok_void_lose_answer");
        List<Purchase> bought = new ArrayList<>();
        for (int index = 0; index < PURCHASES_OF_EACH_BUYER; index++) {
            var purchase = index == 0
                    ? purchases.buyWhatCannotBeIssued()
                    : purchases.buy(tokens.get(random.nextInt(tokens.size())));
            if (random.nextInt(3) == 0) {
                purchases.endDeadline(purchase);
            }
            bought.add(purchase);
        }
        return bought;
    }
}
