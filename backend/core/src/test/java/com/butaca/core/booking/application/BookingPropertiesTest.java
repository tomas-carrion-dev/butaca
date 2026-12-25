package com.butaca.core.booking.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class BookingPropertiesTest {

    private final ApplicationContextRunner application = new ApplicationContextRunner()
            .withUserConfiguration(Configuration.class)
            .withPropertyValues(
                    "butaca.booking.hold-duration=10m",
                    "butaca.booking.sweep-interval=5s",
                    "butaca.booking.sweep-batch-size=100",
                    "butaca.booking.order-deadline=2m");

    @Test
    void readsTheConfiguration() {
        application.run(context -> assertThat(context.getBean(BookingProperties.class))
                .isEqualTo(new BookingProperties(
                        Duration.ofMinutes(10), Duration.ofSeconds(5), 100, Duration.ofMinutes(2))));
    }

    @ParameterizedTest
    @ValueSource(strings = {"hold-duration=0s", "sweep-interval=0s", "sweep-batch-size=0", "order-deadline=0s"})
    void doesNotStartWithAnImpossibleValue(String property) {
        application
                .withPropertyValues("butaca.booking." + property)
                .run(context -> assertThat(context).hasFailed());
    }

    @EnableConfigurationProperties(BookingProperties.class)
    static class Configuration {}
}
