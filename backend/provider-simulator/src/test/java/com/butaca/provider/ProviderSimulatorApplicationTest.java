package com.butaca.provider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.TimeZone;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.SpringApplicationRunListener;
import org.springframework.boot.bootstrap.ConfigurableBootstrapContext;
import org.springframework.boot.logging.LoggingSystem;

class ProviderSimulatorApplicationTest {

    @Test
    void mainSetsUtcBeforeSpringStarts() {
        var before = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("America/Buenos_Aires"));
        try {
            assertThatThrownBy(() -> SpringApplication.withHook(
                            _ -> new StopAtStart(), () -> ProviderSimulatorApplication.main(new String[0])))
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
