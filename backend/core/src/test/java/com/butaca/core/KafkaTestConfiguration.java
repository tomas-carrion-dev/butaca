package com.butaca.core;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.kafka.KafkaContainer;

/**
 * A Kafka of its own for each Spring context, as its PostgreSQL. With only one, two contexts would share a
 * consumer group, and a message would end in the database of the other.
 */
@TestConfiguration(proxyBeanMethods = false)
public class KafkaTestConfiguration {

    /** Undoes what the application.yaml of the tests leaves out. */
    public static final String WITH_MESSAGING = "spring.autoconfigure.exclude=";

    @Bean
    @ServiceConnection
    KafkaContainer kafka() {
        return newKafka();
    }

    /** For a test that starts its own applications. */
    public static KafkaContainer newKafka() {
        // The version of infra/compose.yaml, compiled to start sooner and with less memory
        return new KafkaContainer("apache/kafka-native:4.4.0").withEnv("KAFKA_AUTO_CREATE_TOPICS_ENABLE", "false");
    }
}
