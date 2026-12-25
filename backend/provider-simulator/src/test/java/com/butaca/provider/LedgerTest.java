package com.butaca.provider;

import static com.butaca.provider.PaymentScenario.newReference;
import static com.butaca.provider.PaymentScenario.readyTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.AppenderBase;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;

class LedgerTest {

    private final ProviderClient client = Simulator.client(Simulator.shared());
    private final JdbcClient jdbc = Simulator.shared().getBean(JdbcClient.class);

    /** Even if the code were wrong. */
    @ParameterizedTest
    @CsvSource({"CHARGE, ledger_entry_type_once", "RELEASE, ledger_entry_hold_ends_once"})
    void theDatabaseRejectsASecondEndOfTheHold(String type, String constraint) throws Exception {
        var payment = readyTo("refund", "tok_ok", client);
        var declined = client.followUp("capture", UUID.randomUUID(), payment.authorization());
        assertThat(declined.result()).isEqualTo("ALREADY_CAPTURED");

        assertThatThrownBy(() -> jdbc.sql("""
                        INSERT INTO ledger_entry (operation_id, authorization_id, type, amount_minor_units)
                        VALUES (:operation, :authorization, :type, 150000)
                        """)
                        .param(
                                "operation",
                                UUID.fromString(
                                        declined.body().get("operationId").asString()))
                        .param("authorization", payment.authorization())
                        .param("type", type)
                        .update())
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining(constraint);
    }

    @Test
    void saysWhatMovedAndWhy() throws Exception {
        var key = UUID.randomUUID();
        String reference = newReference();
        var authorized = client.authorize(key, reference, "tok_ok");

        var ledger = client.get("/v1/ledger?reference=" + reference).body();

        assertThat(ledger.has("nextCursor")).isFalse();
        assertThat(ledger.get("items").toString()).isEqualTo("""
                        [{"operationId":"%s","authorizationId":"%s","type":"HOLD",\
                        "amountMinorUnits":150000,"currency":"ARS"}]""".formatted(
                        authorized.body().get("operationId").asString(), authorized.authorizationId()));
    }

    @Test
    void isReadInPages() throws Exception {
        String reference = newReference();
        List<String> authorizations = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            authorizations.add(client.authorize(UUID.randomUUID(), reference, "tok_ok")
                    .authorizationId()
                    .toString());
        }

        List<String> read = new ArrayList<>();
        List<Integer> sizes = new ArrayList<>();
        String cursor = "";
        do {
            var page = client.get("/v1/ledger?limit=2&reference=" + reference + cursor)
                    .body();
            var items = page.get("items");
            sizes.add(items.size());
            items.valueStream()
                    .map(entry -> entry.get("authorizationId").asString())
                    .forEach(read::add);
            cursor =
                    page.has("nextCursor") ? "&cursor=" + page.get("nextCursor").asString() : "";
        } while (!cursor.isEmpty());

        assertThat(sizes).containsExactly(2, 2, 1);
        assertThat(read).isEqualTo(authorizations);
    }

    @Test
    void isReadWithOneQuery() throws Exception {
        String reference = newReference();
        for (int i = 0; i < 3; i++) {
            client.authorize(UUID.randomUUID(), reference, "tok_ok");
        }

        assertThat(queriesOf(() -> client.movements(reference))).hasSize(1);
    }

    private interface Reading {
        List<String> run() throws Exception;
    }

    /** Spring logs each statement that it sends. */
    private static List<String> queriesOf(Reading reading) throws Exception {
        var logger = (Logger) LoggerFactory.getLogger(JdbcTemplate.class);
        List<String> statements = new CopyOnWriteArrayList<>();
        var appender = new AppenderBase<ILoggingEvent>() {
            @Override
            protected void append(ILoggingEvent event) {
                if (event.getFormattedMessage().startsWith("Executing prepared SQL statement")) {
                    statements.add(event.getFormattedMessage());
                }
            }
        };
        var level = logger.getLevel();
        appender.start();
        logger.setLevel(Level.DEBUG);
        logger.addAppender(appender);
        try {
            assertThat(reading.run()).hasSize(3);
        } finally {
            logger.detachAppender(appender);
            logger.setLevel(level);
        }
        return statements;
    }
}
