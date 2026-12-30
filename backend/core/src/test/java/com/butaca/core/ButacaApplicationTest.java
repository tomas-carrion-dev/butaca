package com.butaca.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.TimeZone;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.SpringApplicationRunListener;
import org.springframework.boot.bootstrap.ConfigurableBootstrapContext;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.boot.security.oauth2.server.resource.autoconfigure.OAuth2ResourceServerProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(PostgresTestConfiguration.class)
class ButacaApplicationTest {

    @Test
    void contextStarts() {}

    /** {@code backend/web} tests what these two do. Without them, a token for another API would be accepted. */
    @Test
    void onlyAcceptsTheTokensOfItsRealmForThisApi(@Autowired OAuth2ResourceServerProperties properties) {
        assertThat(properties.getJwt().getIssuerUri()).endsWith("/realms/butaca");
        assertThat(properties.getJwt().getAudiences()).containsExactly("butaca-api");
    }

    @Test
    void mainSetsUtcBeforeSpringStarts() {
        var before = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("America/Buenos_Aires"));
        try {
            assertThatThrownBy(() -> SpringApplication.withHook(
                            application -> new StopAtStart(), () -> ButacaApplication.main(new String[0])))
                    .isInstanceOf(SpringApplication.AbandonedRunException.class);

            assertThat(TimeZone.getDefault().getID()).isEqualTo("UTC");
        } finally {
            TimeZone.setDefault(before);
            // Spring silences the logs until a start ends, and this one never does. Without this, a later
            // test that reads the logs finds nothing
            LoggingSystem.get(getClass().getClassLoader()).cleanUp();
        }
    }

    /** Ends the run before anything starts, so the test needs no database. */
    private static class StopAtStart implements SpringApplicationRunListener {

        @Override
        public void starting(ConfigurableBootstrapContext context) {
            throw new SpringApplication.AbandonedRunException();
        }
    }
}
