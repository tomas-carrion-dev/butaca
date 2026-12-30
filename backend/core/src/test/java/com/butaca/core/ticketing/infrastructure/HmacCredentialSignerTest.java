package com.butaca.core.ticketing.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.core.ticketing.application.TicketCredential;
import com.butaca.core.ticketing.application.TicketId;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class HmacCredentialSignerTest {

    private static final String KEY = Base64.getEncoder().encodeToString("an example key with 32 bytes ...".getBytes());

    private final ApplicationContextRunner application =
            new ApplicationContextRunner().withUserConfiguration(OnlyTheKey.class, HmacCredentialSigner.class);

    /** Without the messages of {@link TicketingConfiguration}, which need the rest of the module. */
    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(TicketingProperties.class)
    static class OnlyTheKey {}

    @Test
    void writesWhatItCanVerify() {
        application.withPropertyValues("butaca.ticketing.signing-key=" + KEY).run(context -> {
            var signer = context.getBean(HmacCredentialSigner.class);
            var credential = new TicketCredential(new TicketId(UUID.randomUUID()), 7);

            assertThat(signer.sign(credential)).hasSize(75).matches("BT1\\.[\\w-]{27}\\.[\\w-]{43}");
            assertThat(signer.verify(signer.sign(credential))).contains(credential);
        });
    }

    @ParameterizedTest
    @CsvSource({
        "'',                                           is missing",
        "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA==, is too short",
        "example?key?that?is?not?base64,               is not Base64",
    })
    void doesNotStartWithoutAGoodKey(String key, String problem) {
        application.withPropertyValues("butaca.ticketing.signing-key=" + key).run(context -> {
            assertThat(context).hasFailed();
            var log = new StringWriter();
            context.getStartupFailure().printStackTrace(new PrintWriter(log));

            assertThat(log.toString())
                    .contains("butaca.ticketing.signing-key " + problem + ". Set BUTACA_TICKET_SIGNING_KEY");
            if (!key.isEmpty()) {
                assertThat(log.toString()).doesNotContain(key);
            }
        });
    }

    @Test
    void doesNotStartWithoutTheProperty() {
        application.run(context -> assertThat(context)
                .getFailure()
                .rootCause()
                .hasMessageStartingWith("butaca.ticketing.signing-key is missing."));
    }

    @Test
    void neverShowsTheKey() {
        assertThat(new TicketingProperties(KEY).toString())
                .contains("TicketingProperties")
                .doesNotContain(KEY);
    }
}
