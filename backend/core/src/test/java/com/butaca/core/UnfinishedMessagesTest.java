package com.butaca.core;

import static com.butaca.core.programs.ButacaModule.BOOKING;
import static com.butaca.core.programs.ButacaModule.CATALOG;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.butaca.contracts.MessageHeaders;
import com.butaca.contracts.catalog.GeneralAdmissionSection;
import com.butaca.contracts.catalog.SalesPolicy;
import com.butaca.contracts.catalog.SalesPolicyChanged;
import com.butaca.contracts.catalog.ShowPublished;
import com.butaca.core.payments.ProviderSimulator;
import com.butaca.core.programs.Butaca;
import com.butaca.shared.Money;
import com.butaca.shared.SectionId;
import com.butaca.shared.ShowId;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.lifecycle.Startables;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;

/** What v0.1.1 saved and did not deliver is delivered after the update, although its listeners changed. */
class UnfinishedMessagesTest {

    private static final PostgreSQLContainer POSTGRES = PostgresTestConfiguration.newPostgres();
    private static final KafkaContainer KAFKA = KafkaTestConfiguration.newKafka();

    private static final String LISTENERS = "com.butaca.core.booking.infrastructure.";
    private static final String MIGRATION = "db/migration/__root/V2__send_unfinished_show_messages_to_kafka.sql";
    private static final Instant SALES_OPEN_AT = Instant.parse("2027-01-10T10:00:00Z");
    private static final ShowId SHOW = new ShowId(UUID.randomUUID());

    private static ProviderSimulator simulator;
    private static Butaca butaca;

    @BeforeAll
    static void updateWithUnfinishedMessages() throws SQLException {
        Startables.deepStart(POSTGRES, KAFKA).join();
        createTheRegistryOfTheEarlierVersion();
        leaveUnfinished("FAILED", published(), "ShowPublishedListener");
        leaveUnfinished("PUBLISHED", policyChanged(), "SalesPolicyChangedListener");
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
    void theyAreDeliveredThroughKafka() {
        await().atMost(Duration.ofSeconds(30))
                .untilAsserted(
                        () -> assertThat(butaca.messagesOnTheirWay().all()).isEmpty());

        assertThat(inBooking("SELECT count(*) FROM booking.section WHERE show_id = ?"))
                .isOne();
        assertThat(inBooking("SELECT version FROM booking.sales_policy WHERE show_id = ?"))
                .isEqualTo(2);
    }

    /** The migration has the name of a class of Modulith, which another version can change. */
    @Test
    void theMigrationNamesTheListenerThatSendsToKafka() throws Exception {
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

        var migration = new ClassPathResource(MIGRATION).getContentAsString(StandardCharsets.UTF_8);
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
            insert.setString(1, LISTENERS + listener + ".on(" + type + ")");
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

    private static SalesPolicyChanged policyChanged() {
        return new SalesPolicyChanged(headers(), SHOW, new SalesPolicy(2, SALES_OPEN_AT, 6));
    }

    private static MessageHeaders headers() {
        return new MessageHeaders(UUID.randomUUID(), Instant.parse("2026-12-24T18:30:00Z"), UUID.randomUUID());
    }
}
