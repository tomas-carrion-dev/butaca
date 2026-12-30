package com.butaca.core.payments;

import static com.butaca.core.payments.PaymentsScenario.newOrder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.butaca.core.payments.application.PaymentProvider;
import com.butaca.core.payments.domain.Operation;
import com.butaca.core.payments.domain.PaymentResult;
import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.logging.LogLevel;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** With the logs of Spring at DEBUG, which write each request to the provider. */
@PaymentsTest
@ExtendWith(OutputCaptureExtension.class)
class PaymentsLogsTest {

    private static final String[] VERBOSE = {"com.butaca", "org.springframework"};

    @Autowired
    private PaymentsScenario scenario;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private PaymentProvider provider;

    @Autowired
    private LoggingSystem logging;

    @BeforeEach
    void logMore() {
        for (String logger : VERBOSE) {
            logging.setLogLevel(logger, LogLevel.DEBUG);
        }
    }

    /** A test that fails must not leave its failure to the next one. */
    @AfterEach
    void resetTheProbe() {
        ((ProviderProbe) provider).reset();
    }

    @AfterEach
    void logAsBefore() {
        for (String logger : VERBOSE) {
            logging.setLogLevel(logger, null);
        }
    }

    @Test
    void theTokenIsNotLoggedAndNotSaved(CapturedOutput output) {
        String declined = "tok_secret";
        String invalid = "tok secret";
        String unanswered = "tok_authorize_lose_answer";
        for (String token : List.of(declined, invalid)) {
            var order = newOrder();
            scenario.authorize(order, token);
            scenario.awaitResults(order, PaymentResult.DECLINED);
        }
        var order = newOrder();
        scenario.authorize(order, unanswered);
        scenario.awaitAttempt(order, Operation.AUTHORIZE, "UNKNOWN");
        scenario.reconcile(order);
        scenario.awaitResults(order, PaymentResult.AUTHORIZED);

        assertThat(output.getAll())
                // Proof that Spring wrote the request
                .contains("AuthorizationRequest[reference=" + order.value())
                .doesNotContain(declined, invalid, unanswered);
        assertThat(savedRows()).isNotEmpty().noneMatch(row -> row.contains("tok"));
    }

    /** The command stays in Kafka until the attempt can be saved. */
    @Test
    void aCommandIsNotLostWhileTheDatabaseDoesNotAnswer(CapturedOutput output, @Autowired PostgreSQLContainer postgres)
            throws SQLException {
        String token = "tok_authorize_slow";
        var order = newOrder();
        try (var other = postgres.createConnection("");
                var statement = other.createStatement()) {
            other.setAutoCommit(false);
            statement.execute("LOCK TABLE payments.payment");
            scenario.authorize(order, token);
            await().atMost(Duration.ofSeconds(20))
                    .until(() -> output.getAll().contains("booking.payment-commands")
                            && output.getAll().contains("could not be handled 1 times"));
            other.rollback();
        }

        scenario.awaitResults(order, PaymentResult.AUTHORIZED);
        scenario.assertChargedOnce(order);
        assertThat(output.getAll()).doesNotContain(token);
    }

    @Test
    void aCallThatFailsDoesNotWriteTheToken(CapturedOutput output) {
        String token = "tok_authorize_slow";
        var order = newOrder();
        ((ProviderProbe) provider).afterTheAnswerTo(Operation.AUTHORIZE, () -> {
            throw new IllegalStateException(token);
        });
        scenario.authorize(order, token);
        await().atMost(Duration.ofSeconds(20)).until(() -> output.getAll().contains("did not end"));

        scenario.reconcile(order);

        scenario.awaitResults(order, PaymentResult.AUTHORIZED);
        assertThat(output.getAll()).doesNotContain(token);
    }

    private List<String> savedRows() {
        return jdbc.sql("""
                        SELECT CAST(p AS TEXT) FROM payments.payment p
                        UNION ALL
                        SELECT CAST(a AS TEXT) FROM payments.attempt a
                        """).query(String.class).list();
    }
}
