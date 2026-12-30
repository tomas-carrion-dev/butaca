package com.butaca.messaging;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.support.ProducerListener;

/** One line for each send that fails. The default of Spring writes the message and two stack traces. */
final class UnconfirmedMessages implements ProducerListener<Object, Object> {

    private static final Logger LOG = LoggerFactory.getLogger(UnconfirmedMessages.class);

    @Override
    public void onError(
            ProducerRecord<Object, Object> message, @Nullable RecordMetadata metadata, @Nullable Exception error) {
        try (var _ = KafkaHeader.logContext(message.headers())) {
            LOG.warn(
                    "Kafka did not confirm message {} for {}: {}. It will be sent again",
                    KafkaHeader.MESSAGE_ID
                            .idIn(message.headers())
                            .map(Object::toString)
                            .orElse("without id"),
                    message.topic(),
                    error == null ? "unknown error" : Failure.describe(error));
        }
    }
}
