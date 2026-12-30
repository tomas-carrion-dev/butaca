package com.butaca.messaging;

import com.butaca.contracts.MessageHeaders;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * What a service sends to one topic. Declare it as a bean: the topic is created when the service starts,
 * and each message published with {@code ApplicationEventPublisher} is sent.
 */
public record OutgoingMessages(String topic, List<Route<?>> routes) {

    public OutgoingMessages {
        routes = List.copyOf(routes);
    }

    public static OutgoingMessages to(String topic) {
        return new OutgoingMessages(topic, List.of());
    }

    /**
     * @param type name of the message in Kafka. Never change it: the stored messages have it
     * @param key messages with the same key go to the same partition
     */
    public <T> OutgoingMessages with(
            String type, Class<T> javaType, Function<T, MessageHeaders> headers, Function<T, UUID> key) {
        var route = new Route<>(type, javaType, headers, key);
        return new OutgoingMessages(
                topic, Stream.concat(routes.stream(), Stream.of(route)).toList());
    }

    /** How one type of message is sent. */
    public record Route<T>(String type, Class<T> javaType, Function<T, MessageHeaders> headers, Function<T, UUID> key) {

        MessageHeaders headersOf(Object message) {
            return headers.apply(javaType.cast(message));
        }

        UUID keyOf(Object message) {
            return key.apply(javaType.cast(message));
        }
    }
}
