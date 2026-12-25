package com.butaca.core.payments.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** With the values of application.yaml. */
class PaymentsPropertiesTest {

    private final ApplicationContextRunner application = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(Configuration.class);

    @Test
    void readsTheConfiguration() {
        application.run(context -> assertThat(context.getBean(PaymentsProperties.class))
                .isEqualTo(new PaymentsProperties(
                        URI.create("http://localhost:8092"),
                        Duration.ofSeconds(1),
                        Duration.ofSeconds(2),
                        16,
                        Duration.ofSeconds(2),
                        Duration.ofSeconds(10),
                        Duration.ofSeconds(2),
                        Duration.ofMinutes(1),
                        Duration.ofMinutes(5))));
    }

    /** The request may leave at the end of its margin, and then the time of the provider starts. */
    @Test
    void theUncertaintyIncludesTheWholeCall() {
        application.run(context -> {
            var properties = context.getBean(PaymentsProperties.class);
            assertThat(properties.longestCall()).isEqualTo(Duration.ofSeconds(5));
            assertThat(properties.longestUncertainty()).isEqualTo(Duration.ofSeconds(15));
        });
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "provider-url=",
                "connect-timeout=0s",
                "read-timeout=0s",
                "max-concurrent-calls=0",
                "dispatch-margin=0s",
                "max-processing-time=0s",
                "reconciliation-interval=0s",
                "longest-check-delay=0s",
                "alert-after=0s"
            })
    void doesNotStartWithAnImpossibleValue(String property) {
        application
                .withPropertyValues("butaca.payments." + property)
                .run(context -> assertThat(context).hasFailed());
    }

    @ParameterizedTest
    @ValueSource(strings = {"localhost:8092", "//localhost:8092", "/provider", "http:/provider", "ftp://localhost"})
    void saysThatTheAddressOfTheProviderIsNotComplete(String address) {
        application
                .withPropertyValues("butaca.payments.provider-url=" + address)
                .run(context -> assertThat(context)
                        .getFailure()
                        .rootCause()
                        .hasMessageContaining("the address of the provider must be complete"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://provider.example", "HTTP://localhost:8092"})
    void acceptsACompleteAddress(String address) {
        application
                .withPropertyValues("butaca.payments.provider-url=" + address)
                .run(context -> assertThat(context).hasNotFailed());
    }

    @EnableConfigurationProperties(PaymentsProperties.class)
    static class Configuration {}
}
