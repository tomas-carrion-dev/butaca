package com.butaca.core;

import static com.butaca.core.programs.ButacaModule.BOOKING;
import static com.butaca.core.programs.ButacaModule.CATALOG;
import static com.butaca.core.programs.ButacaModule.PAYMENTS;
import static com.butaca.core.programs.ButacaModule.TICKETING;
import static com.butaca.core.ticketing.OrderBuilder.anOrder;
import static com.butaca.core.ticketing.OrderBuilder.message;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.butaca.contracts.MessageHeaders;
import com.butaca.contracts.booking.AuthorizePayment;
import com.butaca.contracts.booking.CapturePayment;
import com.butaca.contracts.booking.OrderConfirmed;
import com.butaca.contracts.booking.RefundPayment;
import com.butaca.contracts.booking.VoidPayment;
import com.butaca.contracts.catalog.GeneralAdmissionSection;
import com.butaca.contracts.catalog.SalesPolicy;
import com.butaca.contracts.catalog.SalesPolicyChanged;
import com.butaca.contracts.catalog.ShowPublished;
import com.butaca.contracts.payments.PaymentAuthorized;
import com.butaca.contracts.payments.PaymentCaptureFailed;
import com.butaca.contracts.payments.PaymentCaptured;
import com.butaca.contracts.payments.PaymentDeclined;
import com.butaca.contracts.payments.PaymentRefunded;
import com.butaca.contracts.payments.PaymentUnavailable;
import com.butaca.contracts.payments.PaymentVoided;
import com.butaca.contracts.ticketing.TicketIssueFailed;
import com.butaca.contracts.ticketing.TicketsIssued;
import com.butaca.core.payments.ProviderSimulator;
import com.butaca.core.programs.Butaca;
import com.butaca.shared.Money;
import com.butaca.shared.OrderId;
import com.butaca.shared.SectionId;
import com.butaca.shared.ShowId;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.lifecycle.Startables;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;

/** What v0.1.1 saved and did not deliver is delivered after the update, although its listeners changed. */
@ExtendWith(OutputCaptureExtension.class)
class UnfinishedMessagesTest {

    private static final PostgreSQLContainer POSTGRES = PostgresTestConfiguration.newPostgres();
    private static final KafkaContainer KAFKA = KafkaTestConfiguration.newKafka();

    private static final String BOOKING_LISTENERS = "com.butaca.core.booking.infrastructure.";
    private static final String RESULTS_LISTENER = BOOKING_LISTENERS + "PaymentResultsListener";
    private static final String COMMANDS_LISTENER = "com.butaca.core.payments.infrastructure.PaymentCommandListener";
    private static final String ISSUE_RESULTS_LISTENER = BOOKING_LISTENERS + "IssueResultsListener";
    private static final String CONFIRMED_LISTENER = "com.butaca.core.ticketing.infrastructure.OrderConfirmedListener";
    private static final Instant SALES_OPEN_AT = Instant.parse("2027-01-10T10:00:00Z");
    private static final ShowId SHOW = new ShowId(UUID.randomUUID());
    private static final OrderId TO_AUTHORIZE = new OrderId(UUID.randomUUID());
    private static final OrderId TO_VOID = new OrderId(UUID.randomUUID());
    /** Without a payment, so the only effect of these commands is an error in the logs. */
    private static final OrderId UNKNOWN = new OrderId(UUID.randomUUID());

    private static final List<Record> RESULTS = List.of(
            new PaymentAuthorized(headers(), UNKNOWN),
            new PaymentDeclined(headers(), UNKNOWN),
            new PaymentUnavailable(headers(), UNKNOWN),
            new PaymentCaptured(headers(), UNKNOWN),
            new PaymentCaptureFailed(headers(), UNKNOWN),
            new PaymentVoided(headers(), UNKNOWN),
            new PaymentRefunded(headers(), UNKNOWN));

    private static final List<Record> ISSUE_RESULTS =
            List.of(new TicketsIssued(headers(), UNKNOWN), new TicketIssueFailed(headers(), UNKNOWN));
    private static final OrderConfirmed CONFIRMED =
            message(anOrder().withoutSeats(2).build());

    private static ProviderSimulator simulator;
    private static Butaca butaca;

    @BeforeAll
    static void updateWithUnfinishedMessages() throws SQLException {
        Startables.deepStart(POSTGRES, KAFKA).join();
        createTheRegistryOfTheEarlierVersion();
        leaveUnfinished("FAILED", published(), BOOKING_LISTENERS + "ShowPublishedListener");
        leaveUnfinished("PUBLISHED", policyChanged(), BOOKING_LISTENERS + "SalesPolicyChangedListener");
        leaveUnfinished("PUBLISHED", authorization(), COMMANDS_LISTENER);
        leaveUnfinished("FAILED", new VoidPayment(headers(), TO_VOID, SHOW), COMMANDS_LISTENER);
        leaveUnfinished("PROCESSING", new CapturePayment(headers(), UNKNOWN, SHOW), COMMANDS_LISTENER);
        leaveUnfinished("FAILED", new RefundPayment(headers(), UNKNOWN, SHOW), COMMANDS_LISTENER);
        for (var result : RESULTS) {
            leaveUnfinished("FAILED", result, RESULTS_LISTENER);
        }
        leaveUnfinished("PUBLISHED", CONFIRMED, CONFIRMED_LISTENER);
        for (var result : ISSUE_RESULTS) {
            leaveUnfinished("FAILED", result, ISSUE_RESULTS_LISTENER);
        }
        simulator = new ProviderSimulator(POSTGRES);
        butaca = Butaca.start(POSTGRES, KAFKA, simulator, List.of());
    }

    @AfterAll
    static void stop() {
        if (butaca != null) {
            butaca.close();
        }
        if (simulator != null) {
            simulator.close();
        }
        KAFKA.stop();
        POSTGRES.stop();
    }

    @Test
    void theyAreDeliveredThroughKafka(CapturedOutput output) {
        await().atMost(Duration.ofSeconds(30))
                .untilAsserted(
                        () -> assertThat(butaca.messagesOnTheirWay().all()).isEmpty());

        assertThat(inBooking("SELECT count(*) FROM booking.section WHERE show_id = ?"))
                .isOne();
        assertThat(inBooking("SELECT version FROM booking.sales_policy WHERE show_id = ?"))
                .isEqualTo(2);
        await().atMost(Duration.ofSeconds(30))
                .untilAsserted(() -> assertThat(statusOf(TO_AUTHORIZE)).isEqualTo("AUTHORIZED"));
        assertThat(statusOf(TO_VOID)).isEqualTo("VOIDED");
        assertThat(butaca.databases()
                        .of(TICKETING)
                        .sql("SELECT count(*) FROM ticketing.ticket WHERE order_id = ?")
                        .param(CONFIRMED.orderId().value())
                        .query(Long.class)
                        .single())
                .isEqualTo(2);
        // Their orders do not exist, and whoever receives them says it
        assertThat(output.getAll())
                .contains("order " + UNKNOWN.value() + " has no payment for CAPTURE")
                .contains("order " + UNKNOWN.value() + " has no payment for REFUND");
        assertThat(Stream.concat(RESULTS.stream(), ISSUE_RESULTS.stream()))
                .allSatisfy(result -> assertThat(output.getAll().lines())
                        .anyMatch(line -> line.contains("which does not exist")
                                && line.contains(idOf(result).toString())));
    }

    private static UUID idOf(Record result) {
        return UUID.fromString(
                JsonMapper.shared().valueToTree(result).at("/headers/messageId").stringValue());
    }

    private static String statusOf(OrderId order) {
        return butaca.databases()
                .of(PAYMENTS)
                .sql("SELECT status FROM payments.payment WHERE order_id = ?")
                .param(order.value())
                .query(String.class)
                .single();
    }

    /** The migrations have the name of a class of Modulith, which another version can change. */
    @ParameterizedTest
    @ValueSource(
            strings = {
                "V2__send_unfinished_show_messages_to_kafka.sql",
                "V3__send_unfinished_payment_messages_to_kafka.sql",
                "V4__send_unfinished_ticketing_messages_to_kafka.sql"
            })
    void theMigrationNamesTheListenerThatSendsToKafka(String file) throws Exception {
        var listeners = butaca.bean(CATALOG, TransactionTemplate.class).execute(transaction -> {
            transaction.setRollbackOnly();
            butaca.programOf(CATALOG).application().publishEvent(published());
            // In the connection of the transaction
            return butaca.bean(CATALOG, JdbcClient.class)
                    .sql("""
                            SELECT listener_id FROM events.event_publication
                            WHERE publication_date > now() - INTERVAL '1 minute'
                            """)
                    .query(String.class)
                    .list();
        });

        var migration = new ClassPathResource("db/migration/__root/" + file).getContentAsString(StandardCharsets.UTF_8);
        assertThat(listeners)
                .singleElement()
                .satisfies(listener -> assertThat(migration).contains("SET listener_id = '" + listener + "'"));
    }

    private static long inBooking(String sql) {
        return butaca.databases()
                .of(BOOKING)
                .sql(sql)
                .param(SHOW.value())
                .query(Long.class)
                .single();
    }

    private static void createTheRegistryOfTheEarlierVersion() {
        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration/__root")
                .target("1")
                .load()
                .migrate();
    }

    private static void leaveUnfinished(String status, Object message, String listener) throws SQLException {
        try (var connection = POSTGRES.createConnection("");
                var insert = connection.prepareStatement("""
                        INSERT INTO events.event_publication
                          (id, listener_id, event_type, serialized_event, publication_date, status, completion_attempts)
                        VALUES (gen_random_uuid(), ?, ?, ?, now() - INTERVAL '1 hour', ?, 1)
                        """)) {
            var type = message.getClass().getName();
            insert.setString(1, listener + ".on(" + type + ")");
            insert.setString(2, type);
            insert.setString(3, JsonMapper.shared().writeValueAsString(message));
            insert.setString(4, status);
            insert.executeUpdate();
        }
    }

    private static ShowPublished published() {
        var floor = new GeneralAdmissionSection(
                new SectionId(UUID.randomUUID()), "Floor", new Money(4500, Currency.getInstance("EUR")), 500);
        return new ShowPublished(
                headers(),
                SHOW,
                "Example Show",
                "Example Venue",
                Instant.parse("2027-03-20T21:00:00Z"),
                new SalesPolicy(1, SALES_OPEN_AT, 4),
                List.of(),
                List.of(floor));
    }

    private static AuthorizePayment authorization() {
        return new AuthorizePayment(
                headers(), TO_AUTHORIZE, SHOW, new Money(4500, Currency.getInstance("EUR")), "tok_ok");
    }

    private static SalesPolicyChanged policyChanged() {
        return new SalesPolicyChanged(headers(), SHOW, new SalesPolicy(2, SALES_OPEN_AT, 6));
    }

    private static MessageHeaders headers() {
        return new MessageHeaders(UUID.randomUUID(), Instant.parse("2026-12-24T18:30:00Z"), UUID.randomUUID());
    }
}
