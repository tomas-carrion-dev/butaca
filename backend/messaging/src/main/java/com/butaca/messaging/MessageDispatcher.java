package com.butaca.messaging;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.jspecify.annotations.Nullable;
import org.springframework.kafka.listener.MessageListener;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** Reads each message that a group receives and gives it to its handler. */
final class MessageDispatcher implements MessageListener<byte[], byte[]> {

    private final IncomingMessages incoming;
    private final JsonMapper json;

    MessageDispatcher(IncomingMessages incoming, JsonMapper json) {
        this.incoming = incoming;
        this.json = json;
    }

    @Override
    public void onMessage(ConsumerRecord<byte[], byte[]> received) {
        try (var _ = KafkaHeader.logContext(received.headers())) {
            var type = KafkaHeader.MESSAGE_TYPE.textIn(received.headers());
            var handler = type == null ? null : incoming.handlers().get(type);
            if (handler == null) {
                throw new UnreadableMessage("unknown type");
            }
            handler.handle(read(received.value(), handler.javaType()));
        } catch (LinkageError | AssertionError | StackOverflowError e) {
            // Spring stops the consumer for ever with an Error, and one message can cause these
            throw new IllegalStateException(e);
        }
    }

    private Object read(byte @Nullable [] content, Class<?> javaType) {
        @Nullable Object message;
        try {
            message = content == null ? null : json.readValue(content, javaType);
        } catch (JacksonException e) {
            throw new UnreadableMessage(e.getClass().getName());
        }
        if (message == null) {
            throw new UnreadableMessage("empty message");
        }
        return message;
    }
}
