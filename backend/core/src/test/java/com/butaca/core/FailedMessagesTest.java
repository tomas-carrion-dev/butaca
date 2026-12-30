package com.butaca.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/** A message whose listener failed is delivered again without a restart. */
@SpringBootTest(
        properties = {
            "butaca.events.resubmission-interval=100ms",
            "butaca.events.shortest-wait=100ms",
            "butaca.events.attempts-before-alert=4",
            // Only how often it looks. The ages are the ones of the application
            "spring.modulith.events.staleness.check-interval=200ms"
        })
@Import({PostgresTestConfiguration.class, FailedMessagesTest.Listener.class})
@ExtendWith(OutputCaptureExtension.class)
class FailedMessagesTest {

    private static final Duration LIMIT = Duration.ofSeconds(15);
    private static final int ALWAYS = Integer.MAX_VALUE;
    private static final String SECRET = "Fictional Attendee";

    @Autowired
    private ApplicationEventPublisher events;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private Listener listener;

    record Message(UUID id, String secret) {}

    @AfterEach
    void forgetMessages() {
        jdbc.sql("DELETE FROM events.event_publication").update();
    }

    @Test
    void messagesThatAlwaysFailDoNotHideAHealthyOne(CapturedOutput output) {
        List<UUID> broken = new ArrayList<>();
        for (int index = 0; index < 60; index++) {
            broken.add(publish(ALWAYS));
        }
        await().atMost(LIMIT)
                .untilAsserted(() -> assertThat(broken)
                        .allSatisfy(id -> assertThat(attemptsOf(id)).isGreaterThan(1)));

        var healthy = publish(1);

        await().atMost(LIMIT).until(() -> listener.handled(healthy));
        await().atMost(LIMIT)
                .untilAsserted(() -> assertThat(broken)
                        .allSatisfy(id -> assertThat(attemptsOf(id)).isGreaterThanOrEqualTo(5)));
        assertThat(broken).allSatisfy(id -> assertThat(deliveredTooSoon(id)).isFalse());
        assertThat(output.getAll().lines().filter(line -> line.contains(publicationOf(broken.getFirst()))))
                .isNotEmpty()
                .allSatisfy(line -> assertThat(line).contains(" ERROR ", Message.class.getName()));
        assertThat(output.getAll()).doesNotContain(SECRET);
    }

    /** What a stopped process leaves in each status, with the ages that the application has configured. */
    @Test
    void whatAStoppedProcessLeftIsDeliveredWithoutARestart() {
        Map<String, UUID> left = new ConcurrentHashMap<>();
        for (String status : List.of("PUBLISHED", "PROCESSING", "RESUBMITTED")) {
            left.put(status, leaveAs(status, "3 minutes"));
        }
        var recent = leaveAs("PROCESSING", "1 minute");

        left.values().forEach(id -> await().atMost(LIMIT).until(() -> listener.handled(id)));

        assertThat(listener.handled(recent)).as("One that may still be handled").isFalse();
    }

    /** Written by hand, so that only a new delivery can handle it. */
    private UUID leaveAs(String status, String age) {
        var message = new Message(UUID.randomUUID(), SECRET);
        listener.fail(message.id(), 0);
        jdbc.sql("""
                        INSERT INTO events.event_publication
                          (id, listener_id, event_type, serialized_event, publication_date, last_resubmission_date,
                           status, completion_attempts)
                        VALUES (gen_random_uuid(), :listener, :type, :message, now() - CAST(:age AS INTERVAL),
                                now() - CAST(:age AS INTERVAL), :status, 1)
                        """)
                .param("listener", Listener.class.getName() + ".on(" + Message.class.getName() + ")")
                .param("type", Message.class.getName())
                .param("message", JsonMapper.shared().writeValueAsString(message))
                .param("age", age)
                .param("status", status)
                .update();
        return message.id();
    }

    private UUID publish(int failures) {
        var message = new Message(UUID.randomUUID(), SECRET);
        listener.fail(message.id(), failures);
        transaction.executeWithoutResult(_ -> events.publishEvent(message));
        return message.id();
    }

    private int attemptsOf(UUID id) {
        return jdbc.sql(
                        "SELECT completion_attempts FROM events.event_publication WHERE strpos(serialized_event, ?) > 0")
                .param(id.toString())
                .query(Integer.class)
                .single();
    }

    private String publicationOf(UUID id) {
        return jdbc.sql("SELECT id FROM events.event_publication WHERE strpos(serialized_event, ?) > 0")
                .param(id.toString())
                .query(String.class)
                .single();
    }

    /** The waits before n deliveries add up to at least 100 ms * (2^(n - 1) - 1). */
    private boolean deliveredTooSoon(UUID id) {
        return jdbc.sql("""
                        SELECT last_resubmission_date - publication_date
                               < (power(2, completion_attempts - 1) - 1) * INTERVAL '100 milliseconds'
                        FROM events.event_publication WHERE strpos(serialized_event, ?) > 0
                        """).param(id.toString()).query(Boolean.class).single();
    }

    static class Listener {

        private final Map<UUID, AtomicInteger> failuresLeft = new ConcurrentHashMap<>();
        private final Map<UUID, Boolean> handled = new ConcurrentHashMap<>();

        void fail(UUID id, int times) {
            failuresLeft.put(id, new AtomicInteger(times));
        }

        boolean handled(UUID id) {
            return handled.containsKey(id);
        }

        @ApplicationModuleListener
        void on(Message message) {
            if (failuresLeft.get(message.id()).getAndDecrement() > 0) {
                throw new IllegalStateException("Fails on purpose");
            }
            handled.put(message.id(), true);
        }
    }
}
