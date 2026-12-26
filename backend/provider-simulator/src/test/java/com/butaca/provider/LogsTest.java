package com.butaca.provider;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.logging.LogLevel;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** With the logs of Spring at DEBUG, which write each request and each error. */
@ExtendWith(OutputCaptureExtension.class)
class LogsTest {

    private static final String[] VERBOSE = {"com.butaca", "org.springframework"};

    /** Spring cuts long values in its logs, and the token would be in the part that is missing. */
    private static final String SHORT = "r";

    private final ProviderClient client = Simulator.client(Simulator.shared());
    private final LoggingSystem logging = Simulator.shared().getBean(LoggingSystem.class);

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
    void neverHaveTheToken(CapturedOutput output) throws Exception {
        String unreadable = "tok secret";
        String unknown = "tok_secret";
        String known = "tok_capture_decline";
        assertThat(client.authorize(UUID.randomUUID(), SHORT, unreadable).status())
                .isEqualTo(400);
        assertThat(client.authorize(UUID.randomUUID(), SHORT, unknown).result()).isEqualTo("UNKNOWN_TOKEN");
        var authorized = client.authorize(UUID.randomUUID(), SHORT, known);
        assertThat(client.followUp("capture", UUID.randomUUID(), authorized.authorizationId())
                        .result())
                .isEqualTo("DECLINED_BY_ISSUER");

        assertThat(output.getAll())
                .contains(
                        "AuthorizationRequest[reference=r, amountMinorUnits=150000, currency=ARS]",
                        "MethodArgumentNotValidException")
                .doesNotContain(unreadable, unknown, known);
    }
}
