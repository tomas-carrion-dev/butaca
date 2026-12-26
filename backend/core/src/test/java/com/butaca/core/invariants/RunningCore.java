package com.butaca.core.invariants;

import static org.awaitility.Awaitility.await;

import com.butaca.core.booking.MessageFaults;
import com.butaca.core.booking.WholePurchase;
import com.butaca.core.payments.ProviderSimulator;
import com.butaca.core.payments.RestartedCore;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.function.IntSupplier;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** The application under test, with its real jobs. It can stop in the middle of anything, and start again. */
final class RunningCore implements AutoCloseable {

    private static final int LIMIT_IN_SECONDS = 60;
    private static final int LISTENERS_CUT_SHORT = 5;
    private static final int ONE_LISTENER_FAILS_IN = 12;

    private static final String[] PROPERTIES = {
        "--spring.datasource.hikari.maximum-pool-size=40",
        "--butaca.booking.sweep-interval=100ms",
        "--butaca.booking.sweep-batch-size=5",
        "--butaca.booking.deadline-interval=20ms",
        "--butaca.booking.order-batch-size=5",
        "--butaca.booking.stuck-after=2s",
        "--butaca.booking.stuck-interval=200ms",
        "--butaca.events.resubmission-interval=100ms",
        "--butaca.events.shortest-wait=50ms",
        "--butaca.events.longest-wait=500ms",
        "--butaca.payments.max-concurrent-calls=32",
        "--butaca.payments.read-timeout=1s",
        "--butaca.payments.dispatch-margin=1s",
        // Longer than what the simulator takes to process late
        "--butaca.payments.max-processing-time=3s",
        "--butaca.payments.reconciliation-interval=200ms"
    };

    private final PostgreSQLContainer postgres;
    private final ProviderSimulator simulator;
    private final Random faults;
    private final AtomicInteger failures = new AtomicInteger();
    private final AtomicInteger repetitions = new AtomicInteger();
    private volatile CompletableFuture<ConfigurableApplicationContext> current;

    RunningCore(PostgreSQLContainer postgres, ProviderSimulator simulator, Random faults) {
        this.postgres = postgres;
        this.simulator = simulator;
        this.faults = faults;
        this.current = CompletableFuture.completedFuture(start());
    }

    private ConfigurableApplicationContext start() {
        List<Class<?>> testBeans = new ArrayList<>(WholePurchase.TEST_BEANS);
        testBeans.add(RepeatedCommands.class);
        var application = RestartedCore.start(postgres, simulator, testBeans, PROPERTIES);
        application.getBean(MessageFaults.class).failSome(faults, ONE_LISTENER_FAILS_IN);
        return application;
    }

    /**
     * Uses the application. If it stops meanwhile, nobody knows what it did, so this sends the same again to the
     * next one, as a buyer would.
     */
    <T> T call(Function<ApplicationContext, T> use) {
        while (true) {
            var used = current;
            try {
                return use.apply(
                        used.orTimeout(LIMIT_IN_SECONDS, TimeUnit.SECONDS).join());
            } catch (RuntimeException e) {
                if (used == current) {
                    throw e;
                }
            }
        }
    }

    /**
     * Stops as a process that is cut: the listeners that start now never do their work nor say that they failed,
     * and the open transactions are lost.
     *
     * @param whileStopped what to read before the next one starts
     */
    int restart(IntSupplier whileStopped) {
        var stopping = current.join();
        var next = new CompletableFuture<ConfigurableApplicationContext>();
        try {
            cut(stopping, next);
            int read = whileStopped.getAsInt();
            next.complete(start());
            return read;
        } finally {
            // Only after a failure is it not complete yet. Then nobody must wait for a process that never comes
            next.completeExceptionally(new IllegalStateException("The next process never started"));
        }
    }

    private void cut(ConfigurableApplicationContext stopping, CompletableFuture<ConfigurableApplicationContext> next) {
        var cut = stopping.getBean(MessageFaults.class).holdEverything();
        try {
            await().atMost(Duration.ofSeconds(LIMIT_IN_SECONDS)).until(() -> cut.size() >= LISTENERS_CUT_SHORT);
        } finally {
            current = next;
            count(stopping);
            stopping.close();
            cut.stopProcess();
        }
    }

    private void count(ApplicationContext application) {
        failures.addAndGet(application.getBean(MessageFaults.class).failures());
        repetitions.addAndGet(application.getBean(RepeatedCommands.class).repeated());
    }

    /** Of the listeners, on purpose. Complete after {@link #close}. */
    int failures() {
        return failures.get();
    }

    /** Messages of Booking that arrived again with another id. Complete after {@link #close}. */
    int repetitions() {
        return repetitions.get();
    }

    /** The second time it does nothing. */
    @Override
    public void close() {
        if (!current.isCompletedExceptionally() && current.join().isActive()) {
            var application = current.join();
            count(application);
            application.close();
        }
    }
}
