package com.butaca.core.payments;

import static com.butaca.core.payments.PaymentsScenario.newOrder;
import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.core.payments.domain.Operation;
import com.butaca.core.payments.domain.PaymentResult;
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
    private LoggingSystem logging;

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

    private List<String> savedRows() {
        return jdbc.sql("""
                        SELECT CAST(p AS TEXT) FROM payments.payment p
                        UNION ALL
                        SELECT CAST(a AS TEXT) FROM payments.attempt a
                        """).query(String.class).list();
    }
}
