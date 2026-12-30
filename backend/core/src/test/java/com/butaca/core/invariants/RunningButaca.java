package com.butaca.core.invariants;

import static org.awaitility.Awaitility.await;

import com.butaca.core.booking.MessageFaults;
import com.butaca.core.booking.WholePurchase;
import com.butaca.core.payments.ProviderSimulator;
import com.butaca.core.programs.Butaca;
import com.butaca.core.programs.ButacaModule;
import com.butaca.core.programs.ModuleDatabases;
import com.butaca.core.programs.Program;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.function.IntSupplier;
import org.springframework.context.ApplicationContext;
import org.springframework.kafka.listener.AbstractMessageListenerContainer;
import org.springframework.test.util.ReflectionTestUtils;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** The programs under test, with their real jobs. Each one can stop in the middle of anything, and start again. */
final class RunningButaca implements AutoCloseable {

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
        // A message that fails stops its group while it waits
        "--butaca.messaging.shortest-wait=50ms",
        "--butaca.messaging.longest-wait=500ms",
        // One in 12 fails by chance. With 4 attempts, some would end in the dead letters
        "--butaca.messaging.attempts-per-message=10",
        "--butaca.payments.max-concurrent-calls=32",
        "--butaca.payments.read-timeout=1s",
        "--butaca.payments.dispatch-margin=1s",
        // Longer than what the simulator takes to process late
        "--butaca.payments.max-processing-time=3s",
        "--butaca.payments.reconciliation-interval=200ms"
    };

    private final Butaca butaca;
    private final Random faults;
    private final AtomicInteger failures = new AtomicInteger();
    private final AtomicInteger repetitions = new AtomicInteger();

    RunningButaca(PostgreSQLContainer postgres, KafkaContainer kafka, ProviderSimulator simulator, Random faults) {
        List<Class<?>> testBeans = new ArrayList<>(WholePurchase.TEST_BEANS);
        testBeans.add(RepeatedCommands.class);
        this.faults = faults;
        this.butaca = Butaca.start(postgres, kafka, simulator, testBeans, PROPERTIES);
        butaca.programs().forEach(program -> failSome(program.application()));
    }

    private void failSome(ApplicationContext application) {
        application.getBean(MessageFaults.class).failSome(faults, ONE_LISTENER_FAILS_IN);
    }

    /** Uses the program that has this module, also if it stops meanwhile. */
    <T> T call(ButacaModule module, Function<ApplicationContext, T> use) {
        return butaca.programOf(module).call(use);
    }

    ModuleDatabases databases() {
        return butaca.databases();
    }

    List<String> messagesOnTheirWay() {
        return butaca.messagesOnTheirWay().all();
    }

    /**
     * Stops the program of this module as a process that is cut: the listeners that start now never do their
     * work nor say that they failed, and the open transactions are lost. The other programs go on.
     *
     * @param whileStopped what to read before the next one starts
     */
    int restart(ButacaModule module, IntSupplier whileStopped) {
        var program = butaca.programOf(module);
        boolean started = false;
        try {
            cut(program);
            int read = whileStopped.getAsInt();
            program.startAgain(this::failSome);
            started = true;
            return read;
        } finally {
            if (!started) {
                // Then nobody must wait for a process that never comes
                program.close();
            }
        }
    }

    private void cut(Program program) {
        var application = program.application();
        var cut = application.getBean(MessageFaults.class).holdEverything();
        try {
            await().atMost(Duration.ofSeconds(LIMIT_IN_SECONDS)).until(() -> cut.size() >= LISTENERS_CUT_SHORT);
        } finally {
            count(application);
            doNotWaitForTheConsumers(application);
            program.stop();
            cut.stopProcess();
        }
    }

    /** As a process that is cut. By default, it would wait 10 seconds for each consumer that is held. */
    private static void doNotWaitForTheConsumers(ApplicationContext application) {
        var consumers = (List<?>) Objects.requireNonNull(
                ReflectionTestUtils.getField(application.getBean("messagingStart"), "consumers"));
        consumers.forEach(consumer -> ((AbstractMessageListenerContainer<?, ?>) consumer)
                .getContainerProperties()
                .setShutdownTimeout(1));
    }

    private void count(ApplicationContext application) {
        failures.addAndGet(application.getBean(MessageFaults.class).failures());
        repetitions.addAndGet(application.getBean(RepeatedCommands.class).repeated());
    }

    /** Of the listeners, on purpose. Complete after {@link #countAll}. */
    int failures() {
        return failures.get();
    }

    /** Messages of Booking that arrived again with another id. Complete after {@link #countAll}. */
    int repetitions() {
        return repetitions.get();
    }

    /** Adds what the programs that still run did. Only once, when nothing is on its way. */
    void countAll() {
        butaca.programs().forEach(program -> count(program.application()));
    }

    @Override
    public void close() {
        butaca.close();
    }
}
