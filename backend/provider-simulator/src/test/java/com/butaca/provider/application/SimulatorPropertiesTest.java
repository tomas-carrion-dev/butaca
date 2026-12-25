package com.butaca.provider.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class SimulatorPropertiesTest {

    private final ApplicationContextRunner application = new ApplicationContextRunner()
            .withUserConfiguration(Configuration.class)
            .withPropertyValues("provider-simulator.slow-answer=1s", "provider-simulator.late-processing=5s");

    @Test
    void readsTheConfiguration() {
        application.run(context -> assertThat(context.getBean(SimulatorProperties.class))
                .isEqualTo(new SimulatorProperties(Duration.ofSeconds(1), Duration.ofSeconds(5))));
    }

    /** With a longer wait, a key that was not found could appear after the maximum processing time. */
    @ParameterizedTest
    @ValueSource(strings = {"slow-answer=0s", "slow-answer=11s", "late-processing=0s", "late-processing=5001ms"})
    void doesNotStartWithAnImpossibleValue(String property) {
        application
                .withPropertyValues("provider-simulator." + property)
                .run(context -> assertThat(context).hasFailed());
    }

    @EnableConfigurationProperties(SimulatorProperties.class)
    static class Configuration {}
}
