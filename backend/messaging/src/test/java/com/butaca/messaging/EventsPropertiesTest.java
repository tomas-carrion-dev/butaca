package com.butaca.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class EventsPropertiesTest {

    private final ApplicationContextRunner application = new ApplicationContextRunner()
            .withUserConfiguration(Configuration.class)
            .withPropertyValues(
                    "butaca.events.resubmission-interval=5s",
                    "butaca.events.batch-size=1000",
                    "butaca.events.deliveries-per-run=100",
                    "butaca.events.shortest-wait=2s",
                    "butaca.events.longest-wait=5m",
                    "butaca.events.attempts-before-alert=10");

    @Test
    void readsTheConfiguration() {
        application.run(context -> assertThat(context.getBean(EventsProperties.class))
                .isEqualTo(new EventsProperties(
                        Duration.ofSeconds(5), 1000, 100, Duration.ofSeconds(2), Duration.ofMinutes(5), 10)));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "resubmission-interval=0s",
                "shortest-wait=0s",
                "longest-wait=0s",
                "batch-size=0",
                "deliveries-per-run=0",
                "longest-wait=1s",
                "attempts-before-alert=0"
            })
    void doesNotStartWithAnImpossibleValue(String property) {
        application
                .withPropertyValues("butaca.events." + property)
                .run(context -> assertThat(context).hasFailed());
    }

    @EnableConfigurationProperties(EventsProperties.class)
    static class Configuration {}
}
