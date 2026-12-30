package com.butaca.messaging;

import static com.butaca.messaging.Servers.LIMIT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** What happens with the messages of the registry when a service stops, and in its next start. */
@ExtendWith(OutputCaptureExtension.class)
class StopAndStartTest {

    // Of its own: the other tests stop theirs
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18.7");

    /** It works while the service is stopped. */
    private static JdbcClient database;

    @BeforeAll
    static void startDatabase() {
        POSTGRES.start();
        database = JdbcClient.create(
                new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        start().close();
    }

    @AfterAll
    static void stopDatabase() {
        POSTGRES.stop();
    }

    @BeforeEach
    void forgetMessages() {
        database.sql("DELETE FROM events.event_publication").update();
    }

    @Test
    void theMessageThatIsBeingHandledEndsBeforeTheServiceStops() {
        var message = SeatTaken.any();
        Listener listener;
        try (var service = start()) {
            listener = service.getBean(Listener.class);
            var closing = service.getBean(Closing.class).started;
            // It still needs the database for a second when the service is already stopping
            listener.behaviour(_ -> {
                wait(closing);
                service.getBean(JdbcClient.class)
                        .sql("SELECT 1 FROM pg_sleep(1)")
                        .query(Integer.class)
                        .single();
            });
            publish(service, message);
            await().atMost(LIMIT)
                    .untilAsserted(() -> assertThat(listener.started()).containsExactly(message));
        }

        assertThat(listener.handled()).containsExactly(message);
        assertThat(statuses()).isEmpty();
    }

    /** The next start delivers it at once: the age of a message that was left halfway is still short. */
    @Test
    void aMessageThatTakesLongerThanTheWaitIsDeliveredInTheNextStart() {
        var message = SeatTaken.any();
        Listener stopped;
        try (var service = start()) {
            stopped = service.getBean(Listener.class);
            stopped.behaviour(_ -> wait(new CountDownLatch(1)));
            publish(service, message);
            await().atMost(LIMIT)
                    .untilAsserted(() -> assertThat(stopped.started()).containsExactly(message));
        }
        assertThat(stopped.handled()).isEmpty();
        assertThat(statuses()).hasSize(1);

        try (var service = start()) {
            var listener = service.getBean(Listener.class);
            await().atMost(LIMIT)
                    .untilAsserted(() -> assertThat(listener.handled()).containsExactly(message));
            await().atMost(LIMIT).untilAsserted(() -> assertThat(statuses()).isEmpty());
        }
    }

    /** Such as one that an older version saved in another format. The error of Jackson has the value. */
    @Test
    void anUnreadableMessageDoesNotStopTheStartOrTheRest(CapturedOutput output) {
        var broken = SeatTaken.any();
        var healthy = SeatTaken.any();
        try (var service = start()) {
            service.getBean(Listener.class).behaviour(_ -> {
                throw new IllegalStateException("Fails on purpose");
            });
            publish(service, broken);
            publish(service, healthy);
            await().atMost(LIMIT).untilAsserted(() -> assertThat(statuses()).containsExactly("FAILED", "FAILED"));
        }
        // The first one that Modulith finds, and in the state in which a process that dies leaves it
        var unreadable = database.sql("""
                        UPDATE events.event_publication
                        SET serialized_event = replace(serialized_event, :seat, :secret), status = 'PROCESSING',
                            publication_date = publication_date - INTERVAL '1 second'
                        WHERE strpos(serialized_event, :seat) > 0
                        RETURNING id
                        """)
                .params(Map.of("seat", broken.seat().toString(), "secret", SeatTaken.SECRET))
                .query(UUID.class)
                .single();

        try (var service = start()) {
            var listener = service.getBean(Listener.class);
            await().atMost(LIMIT)
                    .untilAsserted(() -> assertThat(listener.handled()).containsExactly(healthy));
            await().atMost(LIMIT).untilAsserted(() -> assertThat(statuses()).containsExactly("PROCESSING"));
        }

        assertThat(output.getAll().lines().filter(line -> line.contains(unreadable.toString())))
                .singleElement()
                .asString()
                .contains(" ERROR ", "cannot be read");
        assertThat(output.getAll()).doesNotContain(SeatTaken.SECRET);
    }

    /** A newer version can add a field, and then an older one has to finish its messages. */
    @Test
    void aMessageWithANewFieldIsDelivered() {
        var message = SeatTaken.any();
        try (var service = start()) {
            service.getBean(Listener.class).behaviour(_ -> {
                throw new IllegalStateException("Fails on purpose");
            });
            publish(service, message);
            await().atMost(LIMIT).untilAsserted(() -> assertThat(statuses()).containsExactly("FAILED"));
        }
        database.sql("""
                        UPDATE events.event_publication
                        SET serialized_event = (serialized_event::jsonb || '{"newField": 1}')::text
                        """).update();

        try (var service = start()) {
            var listener = service.getBean(Listener.class);
            await().atMost(LIMIT)
                    .untilAsserted(() -> assertThat(listener.handled()).containsExactly(message));
        }
    }

    /** The tests of Spring do it with the contexts that they keep. */
    @Test
    void aServiceThatWasPausedGoesOn() {
        try (var service = start()) {
            service.pause();
            service.restart();
            var message = SeatTaken.any();

            publish(service, message);

            await().atMost(LIMIT)
                    .untilAsserted(
                            () -> assertThat(service.getBean(Listener.class).handled())
                                    .containsExactly(message));
        }
    }

    /** Nothing is delivered again while it runs, so only the start can do it. */
    private static ConfigurableApplicationContext start() {
        return new SpringApplicationBuilder(Service.class)
                .web(WebApplicationType.NONE)
                .run(Stream.of(
                                "butaca.events.resubmission-interval=1h",
                                "spring.datasource.url=" + POSTGRES.getJdbcUrl(),
                                "spring.datasource.username=" + POSTGRES.getUsername(),
                                "spring.datasource.password=" + POSTGRES.getPassword())
                        .map(property -> "--" + property)
                        .toArray(String[]::new));
    }

    private static void publish(ConfigurableApplicationContext service, SeatTaken message) {
        service.getBean(TransactionTemplate.class).executeWithoutResult(_ -> service.publishEvent(message));
    }

    private static List<String> statuses() {
        return database.sql("SELECT status FROM events.event_publication")
                .query(String.class)
                .list();
    }

    private static void wait(CountDownLatch end) {
        try {
            end.await();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @Import({Listener.class, Closing.class})
    static class Service {}

    /** Before anything stops. */
    static class Closing {

        final CountDownLatch started = new CountDownLatch(1);

        @EventListener
        void on(ContextClosedEvent event) {
            started.countDown();
        }
    }

    static class Listener {

        private final List<SeatTaken> started = new CopyOnWriteArrayList<>();
        private final List<SeatTaken> handled = new CopyOnWriteArrayList<>();
        private volatile Consumer<SeatTaken> behaviour = _ -> {};

        // Methods, not field access: callers hold a proxy, whose own fields are empty
        List<SeatTaken> started() {
            return started;
        }

        List<SeatTaken> handled() {
            return handled;
        }

        void behaviour(Consumer<SeatTaken> next) {
            behaviour = next;
        }

        @ApplicationModuleListener
        void on(SeatTaken message) {
            started.add(message);
            behaviour.accept(message);
            handled.add(message);
        }
    }
}
