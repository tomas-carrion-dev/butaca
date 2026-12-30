package com.butaca.core.ticketing.infrastructure.http;

import static com.butaca.core.Accounts.buyer;
import static com.butaca.core.Accounts.gateStaff;
import static com.butaca.core.ticketing.OrderBuilder.anOrder;
import static com.butaca.core.ticketing.OrderBuilder.message;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.butaca.core.programs.MessagesOnTheirWay;
import com.butaca.core.ticketing.OrderBuilder;
import com.butaca.core.ticketing.PublishedResults;
import com.butaca.core.ticketing.TicketingScenario;
import com.butaca.core.ticketing.TicketingTest;
import com.butaca.core.ticketing.application.ConfirmedOrder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.logging.LogLevel;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** With the logs of Spring at DEBUG, which write each request, answer and message. */
@TicketingTest
@ExtendWith(OutputCaptureExtension.class)
class TicketingLogsTest {

    private static final Duration LIMIT = Duration.ofSeconds(30);
    private static final String[] VERBOSE = {"com.butaca", "org.springframework"};
    /** Spring writes the headers of a message that it could not send like this. */
    private static final String NAME_AS_BYTES = Arrays.toString(OrderBuilder.ATTENDEE.getBytes(StandardCharsets.UTF_8))
            .replaceAll("[\\[\\]]", "");

    @Autowired
    private MockMvc api;

    @Autowired
    private TicketingScenario scenario;

    @Autowired
    private PublishedResults results;

    @Autowired
    private ApplicationEventPublisher events;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private LoggingSystem logging;

    @Autowired
    private MessagesOnTheirWay messages;

    @Autowired
    private JdbcClient jdbc;

    @BeforeEach
    void logMore() {
        for (String logger : VERBOSE) {
            logging.setLogLevel(logger, LogLevel.DEBUG);
        }
    }

    @AfterEach
    void logAsBefore() {
        for (String logger : VERBOSE) {
            logging.setLogLevel(logger, null);
        }
    }

    @Test
    void neverHaveTheCodeTheKeyOrTheName(
            CapturedOutput output, @Value("${butaca.ticketing.signing-key}") String signingKey) throws Exception {
        var order = anOrder().withoutSeats(1).build();
        publish(order);
        awaitDelivery(order);
        String code = scenario.codeOf(order);
        String altered = code.substring(0, code.length() - 2) + "..";
        var show = order.show().id().value();

        var ticket = scenario.ticketsOf(order.id()).getFirst().value();
        assertThat(send(get("/api/v1/tickets").with(buyer(order.buyer().value().toString()))))
                .isEqualTo(200);
        assertThat(send(get("/api/v1/tickets/" + ticket + "/credential")
                        .with(buyer(order.buyer().value().toString()))))
                .isEqualTo(200);
        assertThat(send(checkIn(show, code))).isEqualTo(201);
        assertThat(send(checkIn(show, code))).isEqualTo(409);
        assertThat(send(checkIn(UUID.randomUUID(), code))).isEqualTo(422);
        assertThat(send(checkIn(show, altered))).isEqualTo(422);

        assertThat(output.getAll())
                .contains("CheckInRequest[", "CheckInDetails[", "CredentialDetails[")
                .doesNotContain(code, altered, signingKey, OrderBuilder.ATTENDEE, NAME_AS_BYTES);
    }

    /** The message stays in Kafka until the tickets can be saved. */
    @Test
    void aPaidOrderIsNotLostWhileTheDatabaseDoesNotAnswer(
            CapturedOutput output, @Autowired PostgreSQLContainer postgres) throws SQLException {
        var order = anOrder().withoutSeats(2).build();
        try (var other = postgres.createConnection("");
                var statement = other.createStatement()) {
            other.setAutoCommit(false);
            statement.execute("LOCK TABLE ticketing.ticket");
            publish(order);
            await().atMost(LIMIT)
                    .until(() -> output.getAll()
                            .lines()
                            .anyMatch(line -> line.contains("booking.order-events")
                                    && line.contains("could not be handled 1 times")));
            other.rollback();
        }

        awaitDelivery(order);
        assertThat(scenario.ticketsOf(order.id())).hasSize(2);
        assertThat(results.issued(order.id())).hasSize(1);
        assertThat(output.getAll()).doesNotContain(OrderBuilder.ATTENDEE, NAME_AS_BYTES);
    }

    /** PostgreSQL writes the whole row in its error, with the name. */
    @Test
    void aRowThatTheDatabaseRejectsDoesNotWriteTheName(CapturedOutput output, @Autowired KafkaContainer kafka)
            throws Exception {
        var rejected = anOrder().withoutSeats(1);
        var order = rejected.build();
        jdbc.sql("ALTER TABLE ticketing.ticket ADD CONSTRAINT ticket_rejected CHECK (order_id <> '%s') NOT VALID"
                        .formatted(order.id().value()))
                .update();
        try {
            assertThatThrownBy(() -> scenario.issue(rejected))
                    .hasStackTraceContaining("Failing row contains")
                    .hasStackTraceContaining(OrderBuilder.ATTENDEE);

            publish(order);

            await().atMost(LIMIT).until(() -> output.getAll().contains("is now in ticketing.dlq"));
            assertThat(output.getAll())
                    .contains("It will be delivered again")
                    .doesNotContain("Failing row", OrderBuilder.ATTENDEE, NAME_AS_BYTES);
        } finally {
            jdbc.sql("ALTER TABLE ticketing.ticket DROP CONSTRAINT ticket_rejected")
                    .update();
            forgetDeadLetters(kafka);
        }
        // Kafka gives it again until the group says that it is over with it
        awaitDelivery(order);
    }

    /** They count as not handled, and the next tests with this Kafka would wait for them. */
    private static void forgetDeadLetters(KafkaContainer kafka) throws Exception {
        try (var admin =
                Admin.create(Map.of(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers()))) {
            admin.deleteTopics(List.of("ticketing.dlq")).all().get();
            await().atMost(LIMIT).until(() -> !admin.listTopics().names().get().contains("ticketing.dlq"));
            admin.createTopics(List.of(new NewTopic("ticketing.dlq", Optional.empty(), Optional.empty())))
                    .all()
                    .get();
        }
    }

    @Test
    void aMessageThatKafkaDoesNotReceiveDoesNotWriteTheName(
            CapturedOutput output, @Autowired KafkaContainer kafka, @Autowired FailedEventPublications failed) {
        // Its topics exist from here on, also if this test is the first one
        var before = anOrder().withoutSeats(1).build();
        publish(before);
        awaitDelivery(before);
        var order = anOrder().withoutSeats(1).build();
        kafka.getDockerClient().pauseContainerCmd(kafka.getContainerId()).exec();
        try {
            publish(order);
            await().atMost(LIMIT).until(() -> statusInTheRegistry(order).contains("FAILED"));
        } finally {
            kafka.getDockerClient().unpauseContainerCmd(kafka.getContainerId()).exec();
        }
        failed.resubmit(ResubmissionOptions.defaults());

        awaitDelivery(order);
        assertThat(scenario.ticketsOf(order.id())).hasSize(1);
        assertThat(output.getAll()).doesNotContain(OrderBuilder.ATTENDEE, NAME_AS_BYTES);
    }

    private List<String> statusInTheRegistry(ConfirmedOrder order) {
        return jdbc.sql("SELECT status FROM events.event_publication WHERE strpos(serialized_event, ?) > 0")
                .param(order.id().value().toString())
                .query(String.class)
                .list();
    }

    private void publish(ConfirmedOrder order) {
        transaction.executeWithoutResult(_ -> events.publishEvent(message(order)));
    }

    private void awaitDelivery(ConfirmedOrder order) {
        await().atMost(LIMIT)
                .untilAsserted(() -> assertThat(messages.of(order.id())).isEmpty());
    }

    private static MockHttpServletRequestBuilder checkIn(UUID show, String code) {
        return post("/api/v1/check-ins")
                .with(gateStaff(UUID.randomUUID().toString()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"showId": "%s", "deviceId": "%s", "credential": "%s"}""".formatted(show, UUID.randomUUID(), code));
    }

    private int send(MockHttpServletRequestBuilder request) throws Exception {
        return api.perform(request).andReturn().getResponse().getStatus();
    }
}
