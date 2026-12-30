package com.butaca.messaging;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * What a consumer group receives. Declare it as a bean. The list of types is closed: a message of any
 * other type goes to the dead-letter topic of the group.
 *
 * <p>A handler can receive the same message again, and late. Its transaction ends before it returns,
 * because after that the message counts as handled.
 */
public record IncomingMessages(String group, List<String> topics, Map<String, Handler<?>> handlers) {

    public IncomingMessages {
        topics = List.copyOf(topics);
        handlers = Map.copyOf(handlers);
    }

    public static IncomingMessages of(String group, String... topics) {
        return new IncomingMessages(group, List.of(topics), Map.of());
    }

    /** @param type name of the message in Kafka, the one that its sender declares */
    public <T> IncomingMessages with(String type, Class<T> javaType, Consumer<T> action) {
        var all = new HashMap<>(handlers);
        if (all.put(type, new Handler<>(javaType, action)) != null) {
            throw new IllegalArgumentException("Two handlers for the type " + type);
        }
        return new IncomingMessages(group, topics, all);
    }

    String deadLetterTopic() {
        return group + ".dlq";
    }

    /** What is done with one type of message. */
    public record Handler<T>(Class<T> javaType, Consumer<T> action) {

        void handle(Object message) {
            action.accept(javaType.cast(message));
        }
    }
}
