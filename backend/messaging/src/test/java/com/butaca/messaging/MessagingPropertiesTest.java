package com.butaca.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.kafka.autoconfigure.KafkaAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;

/** When the module starts, and with which limits. Nothing here connects to Kafka. */
class MessagingPropertiesTest {

    private final ApplicationContextRunner idle = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    KafkaMessagingAutoConfiguration.class,
                    KafkaAutoConfiguration.class,
                    JacksonAutoConfiguration.class))
            .withPropertyValues(
                    "spring.kafka.bootstrap-servers=localhost:1", "spring.modulith.events.staleness.processing=2m");

    private final ApplicationContextRunner sending =
            idle.withBean(OutgoingMessages.class, () -> OutgoingMessages.to("seats"));

    @Test
    void doesNothingWithoutMessages() {
        idle.run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(MessagingStart.class));
    }

    @Test
    void startsWithOnlyOneOfTheTwo() {
        sending.run(context -> assertThat(context).hasSingleBean(MessagingStart.class));
        idle.withBean(IncomingMessages.class, () -> IncomingMessages.of("group", "seats"))
                .run(context -> assertThat(context).hasSingleBean(MessagingStart.class));
    }

    /** A service cannot weaken them by accident with the properties of Spring. */
    @Test
    void theRulesOfDeliveryAreFixed() {
        sending.withPropertyValues("spring.kafka.producer.acks=0", "spring.kafka.consumer.enable-auto-commit=true")
                .run(context -> {
                    DefaultKafkaProducerFactory<?, ?> producers = context.getBean(DefaultKafkaProducerFactory.class);
                    DefaultKafkaConsumerFactory<?, ?> consumers = context.getBean(DefaultKafkaConsumerFactory.class);
                    assertThat(producers.getConfigurationProperties())
                            .containsEntry("acks", "all")
                            .containsEntry("enable.idempotence", true)
                            .containsEntry("max.block.ms", 10_000L)
                            .containsEntry("delivery.timeout.ms", 30_000);
                    assertThat(consumers.getConfigurationProperties())
                            .containsEntry("enable.auto.commit", false)
                            .containsEntry("session.timeout.ms", 10_000);
                });
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "butaca.messaging.confirmation-timeout=110s",
                "butaca.messaging.connection-timeout=0s",
                "butaca.messaging.longest-wait=5m",
                "butaca.messaging.longest-wait=100ms",
                "butaca.messaging.attempts-per-message=0",
                "butaca.messaging.attempts-before-alert=0",
                "spring.modulith.events.staleness.processing=40s"
            })
    void doesNotStartWithAnImpossibleValue(String property) {
        sending.withPropertyValues(property).run(context -> assertThat(context).hasFailed());
    }

    /** If not, it would fail with the first message, and not when the service starts. */
    @Test
    void doesNotStartIfATypeGoesToTwoTopics() {
        var one = OutgoingMessages.to("one").with("SeatTaken", SeatTaken.class, SeatTaken::headers, SeatTaken::seat);
        idle.withBean("one", OutgoingMessages.class, () -> one)
                .withBean("two", OutgoingMessages.class, () -> new OutgoingMessages("two", one.routes()))
                .run(context -> assertThat(context).hasFailed());
    }

    /** Each one would send the types of the other to the dead letters. */
    @Test
    void doesNotStartWithTwoDeclarationsOfOneGroup() {
        idle.withBean("one", IncomingMessages.class, () -> IncomingMessages.of("group", "seats"))
                .withBean("two", IncomingMessages.class, () -> IncomingMessages.of("group", "others"))
                .run(context -> assertThat(context)
                        .getFailure()
                        .rootCause()
                        .hasMessageContaining("group")
                        .isInstanceOf(IllegalStateException.class));
    }

    /** Without it, nobody sends again what a stopped process left halfway. */
    @Test
    void doesNotStartWithoutTheStaleness() {
        sending.withPropertyValues("spring.modulith.events.staleness.processing=")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void theLongestSendIsShorterThanTheStaleness() {
        sending.run(
                context -> assertThat(context.getBean(MessagingProperties.class).longestSend())
                        .isEqualTo(Duration.ofSeconds(40)));
    }
}
