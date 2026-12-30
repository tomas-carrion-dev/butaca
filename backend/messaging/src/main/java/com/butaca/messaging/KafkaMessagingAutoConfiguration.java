package com.butaca.messaging;

import com.butaca.messaging.KafkaMessagingAutoConfiguration.SomethingToSendOrReceive;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.apache.kafka.clients.CommonClientConfigs;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.config.TopicConfig;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.AnyNestedCondition;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.kafka.autoconfigure.DefaultKafkaConsumerFactoryCustomizer;
import org.springframework.boot.kafka.autoconfigure.DefaultKafkaProducerFactoryCustomizer;
import org.springframework.boot.kafka.autoconfigure.KafkaAutoConfiguration;
import org.springframework.boot.logging.LogLevel;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Role;
import org.springframework.core.env.Environment;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.support.SimpleKafkaHeaderMapper;
import org.springframework.kafka.support.converter.MessagingMessageConverter;
import org.springframework.modulith.events.EventExternalizationConfiguration;
import org.springframework.modulith.events.config.EventExternalizationAutoConfiguration;
import org.springframework.util.function.SingletonSupplier;
import tools.jackson.databind.json.JsonMapper;

/** Only for a service that declares {@link OutgoingMessages} or {@link IncomingMessages}. */
@AutoConfiguration(
        before = {EventExternalizationAutoConfiguration.class, KafkaAutoConfiguration.class},
        beforeName = "org.springframework.modulith.events.kafka.KafkaJacksonConfiguration")
@Conditional(SomethingToSendOrReceive.class)
@EnableConfigurationProperties(MessagingProperties.class)
class KafkaMessagingAutoConfiguration {

    /** Enough for the consumers of several instances. It can grow later, but the keys then change place. */
    private static final int PARTITIONS = 6;

    /**
     * A consumer that dies without closing keeps its partitions for this long. The default is 45 seconds.
     * Three times the interval between the signals that it is alive, so losing one changes nothing.
     */
    private static final Duration SESSION_TIMEOUT = Duration.ofSeconds(10);

    /**
     * What is read at once has to be handled within {@link MessagingProperties#MAX_POLL_INTERVAL},
     * together with the longest wait. With the default, 500, it would be half a second for each message.
     */
    private static final int MESSAGES_PER_POLL = 50;

    /**
     * The other value looks for the addresses again each time that no broker answers, and writes it. With
     * Kafka stopped, that was more than a thousand lines in a second. Here the address is always the same name.
     */
    private static final Map<String, Object> ONE_ADDRESS =
            Map.of(CommonClientConfigs.METADATA_RECOVERY_STRATEGY_CONFIG, "none");

    /** For each request to create the topics. There is always another attempt. */
    private static final int ADMIN_TIMEOUT_IN_SECONDS = 10;

    /** Writes a second stack trace for each send that fails. It only listens to the messages that leave. */
    private static final String REPEATED_ERRORS = EventExternalizationAutoConfiguration.class.getName()
            + "$ConditionalTransactionalApplicationListenerMethodAdapter";

    private static final String STALENESS = "spring.modulith.events.staleness.processing";

    @Bean
    @Role(BeanDefinition.ROLE_INFRASTRUCTURE)
    static EventExternalizationConfiguration messagesThatLeave(
            ObjectProvider<OutgoingMessages> outgoing, ObjectProvider<JsonMapper> json) {
        return OutgoingRoutes.asConfiguration(SingletonSupplier.of(
                () -> new OutgoingRoutes(outgoing.orderedStream().toList(), json.getObject())));
    }

    /** Without the one of Modulith, which adds a header with the name of the Java class. */
    @Bean
    MessagingMessageConverter kafkaMessageConverter() {
        var converter = new MessagingMessageConverter();
        converter.setHeaderMapper(new SimpleKafkaHeaderMapper());
        return converter;
    }

    @Bean
    UnconfirmedMessages unconfirmedMessages() {
        LoggingSystem.get(getClass().getClassLoader()).setLogLevel(REPEATED_ERRORS, LogLevel.OFF);
        return new UnconfirmedMessages();
    }

    @Bean
    DefaultKafkaProducerFactoryCustomizer reliableProducer(MessagingProperties properties, Environment environment) {
        var staleness = Binder.get(environment)
                .bind(STALENESS, Duration.class)
                .orElseThrow(() -> new IllegalStateException(
                        STALENESS + " is not set, so what a stopped process left would not be sent"));
        if (properties.longestSend().compareTo(staleness) >= 0) {
            throw new IllegalStateException(
                    "A message could be sent again while it is still leaving: the longest send, %s, must be shorter than %s, %s"
                            .formatted(properties.longestSend(), STALENESS, staleness));
        }
        return factory -> {
            factory.updateConfigs(ONE_ADDRESS);
            factory.updateConfigs(Map.of(
                    ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG,
                    ByteArraySerializer.class,
                    ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG,
                    ByteArraySerializer.class,
                    ProducerConfig.ACKS_CONFIG,
                    "all",
                    ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG,
                    true,
                    ProducerConfig.MAX_BLOCK_MS_CONFIG,
                    properties.connectionTimeout().toMillis(),
                    ProducerConfig.DELIVERY_TIMEOUT_MS_CONFIG,
                    (int) properties.confirmationTimeout().toMillis(),
                    // Half, so there is time for a second attempt
                    ProducerConfig.REQUEST_TIMEOUT_MS_CONFIG,
                    (int) properties.confirmationTimeout().toMillis() / 2));
        };
    }

    @Bean
    DefaultKafkaConsumerFactoryCustomizer reliableConsumer() {
        return factory -> {
            factory.updateConfigs(ONE_ADDRESS);
            factory.updateConfigs(Map.of(
                    ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG,
                    ByteArrayDeserializer.class,
                    ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG,
                    ByteArrayDeserializer.class,
                    // The container commits, after the handler
                    ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG,
                    false,
                    // A new group also needs what was sent before it existed
                    ConsumerConfig.AUTO_OFFSET_RESET_CONFIG,
                    "earliest",
                    ConsumerConfig.MAX_POLL_RECORDS_CONFIG,
                    MESSAGES_PER_POLL,
                    CommonClientConfigs.MAX_POLL_INTERVAL_MS_CONFIG,
                    (int) MessagingProperties.MAX_POLL_INTERVAL.toMillis(),
                    CommonClientConfigs.SESSION_TIMEOUT_MS_CONFIG,
                    (int) SESSION_TIMEOUT.toMillis()));
        };
    }

    @Bean
    ConsumerContainers consumerContainers(
            ConsumerFactory<Object, Object> consumers,
            KafkaOperations<Object, Object> kafka,
            MessagingProperties properties,
            JsonMapper json) {
        return new ConsumerContainers(consumers, kafka, properties, json);
    }

    @Bean
    MessagingStart messagingStart(
            KafkaAdmin admin,
            ObjectProvider<OutgoingMessages> outgoing,
            ObjectProvider<IncomingMessages> incoming,
            ConsumerContainers containers) {
        var topics = Stream.concat(
                outgoing.stream()
                        .map(messages -> new NewTopic(messages.topic(), Optional.of(PARTITIONS), Optional.empty())),
                incoming.stream().map(messages -> deadLetterTopic(messages.deadLetterTopic())));
        return new MessagingStart(
                ownAdmin(admin),
                topics.toList(),
                incoming.stream().map(containers::create).toList());
    }

    private static KafkaAdmin ownAdmin(KafkaAdmin admin) {
        var configuration = new HashMap<>(admin.getConfigurationProperties());
        configuration.putAll(ONE_ADDRESS);
        var ownAdmin = new KafkaAdmin(configuration);
        ownAdmin.setOperationTimeout(ADMIN_TIMEOUT_IN_SECONDS);
        return ownAdmin;
    }

    /** Its messages wait for a person, so they do not expire. */
    private static NewTopic deadLetterTopic(String name) {
        return new NewTopic(name, Optional.of(1), Optional.empty())
                .configs(Map.of(TopicConfig.RETENTION_MS_CONFIG, "-1"));
    }

    static class SomethingToSendOrReceive extends AnyNestedCondition {

        SomethingToSendOrReceive() {
            super(ConfigurationPhase.REGISTER_BEAN);
        }

        @ConditionalOnBean(OutgoingMessages.class)
        static class Sends {}

        @ConditionalOnBean(IncomingMessages.class)
        static class Receives {}
    }
}
