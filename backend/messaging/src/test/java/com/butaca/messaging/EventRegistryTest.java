package com.butaca.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** What a run does with the real registry, in a service that does not use Kafka. */
@SpringBootTest(classes = EventRegistryTest.Service.class, properties = "butaca.events.resubmission-interval=1h")
@ExtendWith(OutputCaptureExtension.class)
class EventRegistryTest {

    private static final Duration LIMIT = Duration.ofSeconds(10);

    // Of its own: the other tests stop theirs
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18.7");

    @Autowired
    private ApplicationEventPublisher events;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private Listener listener;

    @Autowired
    private FailedMessagesJob job;

    @DynamicPropertySource
    static void connect(DynamicPropertyRegistry properties) {
        POSTGRES.start();
        properties.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        properties.add("spring.datasource.username", POSTGRES::getUsername);
        properties.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @BeforeEach
    void reset() {
        jdbc.sql("DELETE FROM events.event_publication").update();
        listener.fail(false);
        listener.received().clear();
        listener.correlationIds().clear();
    }

    /** More messages than the limit: one run delivers up to it, and the next one the rest. */
    @Test
    void aRunDoesNotDeliverEverythingAtOnce() {
        listener.fail(true);
        for (int index = 0; index < 130; index++) {
            publish(SeatTaken.any());
        }
        await().atMost(LIMIT)
                .untilAsserted(() -> assertThat(statuses()).hasSize(130).containsOnly("FAILED"));
        jdbc.sql("UPDATE events.event_publication SET last_resubmission_date = now() - INTERVAL '1 hour'")
                .update();
        listener.fail(false);

        job.run();
        await().atMost(LIMIT).untilAsserted(() -> assertThat(statuses()).hasSize(30));
        assertThat(statuses()).containsOnly("FAILED");
        assertThat(listener.received()).hasSize(100);

        job.run();
        await().atMost(LIMIT).untilAsserted(() -> assertThat(statuses()).isEmpty());
        assertThat(listener.received()).hasSize(130).doesNotHaveDuplicates();
    }

    /** Such as one that an older version saved in another format. It is older, so Modulith takes it first. */
    @Test
    void anUnreadableMessageDoesNotStopTheRest(CapturedOutput output) {
        listener.fail(true);
        publish(SeatTaken.any());
        await().atMost(LIMIT).untilAsserted(() -> assertThat(statuses()).containsExactly("FAILED"));
        // The message is cut, and still has the name
        var unreadable = jdbc.sql("""
                        UPDATE events.event_publication
                        SET serialized_event = left(serialized_event, -1), publication_date = now() - INTERVAL '2 hours',
                            last_resubmission_date = now() - INTERVAL '2 hours'
                        RETURNING id
                        """).query(String.class).single();
        var healthy = SeatTaken.any();
        publish(healthy);
        await().atMost(LIMIT).untilAsserted(() -> assertThat(statuses()).containsExactly("FAILED", "FAILED"));
        jdbc.sql("UPDATE events.event_publication SET last_resubmission_date = now() - INTERVAL '1 hour' WHERE id <> ?")
                .param(UUID.fromString(unreadable))
                .update();
        listener.fail(false);

        job.run();

        await().atMost(LIMIT)
                .untilAsserted(() -> assertThat(listener.received()).containsExactly(healthy));
        await().atMost(LIMIT).untilAsserted(() -> assertThat(statuses()).containsExactly("FAILED"));
        job.run();
        assertThat(output.getAll().lines().filter(line -> line.contains(unreadable)))
                .singleElement()
                .asString()
                .contains(" ERROR ");
        assertThat(output.getAll()).doesNotContain(SeatTaken.SECRET);
    }

    /** The listener runs in another thread. */
    @Test
    void theLogsOfAListenerHaveTheIdOfWhoPublished() {
        var id = UUID.randomUUID().toString();

        try (var _ = MDC.putCloseable("correlationId", id)) {
            publish(SeatTaken.any());
        }
        await().atMost(LIMIT)
                .untilAsserted(() -> assertThat(listener.correlationIds()).containsExactly(id));
        publish(SeatTaken.any());

        await().atMost(LIMIT)
                .untilAsserted(() -> assertThat(listener.correlationIds()).containsExactly(id, "none"));
    }

    private void publish(SeatTaken message) {
        transaction.executeWithoutResult(_ -> events.publishEvent(message));
    }

    private List<String> statuses() {
        return jdbc.sql("SELECT status FROM events.event_publication")
                .query(String.class)
                .list();
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @Import(Listener.class)
    static class Service {}

    static class Listener {

        private final List<SeatTaken> received = new CopyOnWriteArrayList<>();
        private final List<String> correlationIds = new CopyOnWriteArrayList<>();
        private volatile boolean failing;

        // Methods, not field access: callers hold a proxy, whose own fields are empty
        List<SeatTaken> received() {
            return received;
        }

        List<String> correlationIds() {
            return correlationIds;
        }

        void fail(boolean fail) {
            failing = fail;
        }

        @ApplicationModuleListener
        void on(SeatTaken message) {
            if (failing) {
                throw new IllegalStateException("Fails on purpose");
            }
            correlationIds.add(Objects.requireNonNullElse(MDC.get("correlationId"), "none"));
            received.add(message);
        }
    }
}
