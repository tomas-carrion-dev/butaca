package com.butaca.messaging;

import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.KafkaMessageListenerContainer;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/** Creates the consumer of each group: one thread, which handles its messages one after the other. */
final class ConsumerContainers {

    private final ConsumerFactory<Object, Object> consumers;
    private final KafkaOperations<Object, Object> kafka;
    private final MessagingProperties properties;
    private final JsonMapper json;

    ConsumerContainers(
            ConsumerFactory<Object, Object> consumers,
            KafkaOperations<Object, Object> kafka,
            MessagingProperties properties,
            JsonMapper json) {
        this.consumers = consumers;
        this.kafka = kafka;
        this.properties = properties;
        // The service may be strict with its HTTP requests. A message with a new field is still valid
        this.json = json.rebuild()
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .build();
    }

    KafkaMessageListenerContainer<Object, Object> create(IncomingMessages incoming) {
        var settings = new ContainerProperties(incoming.topics().toArray(String[]::new));
        settings.setGroupId(incoming.group());
        // When the service stops, it ends the message that it has and leaves the others that it read with it
        settings.setStopImmediate(true);
        settings.setMessageListener(new MessageDispatcher(incoming, json));
        var container = new KafkaMessageListenerContainer<>(consumers, settings);
        container.setBeanName(incoming.group());
        container.setCommonErrorHandler(new FailedDeliveries(incoming.deadLetterTopic(), kafka, properties));
        return container;
    }
}
