package com.butaca.messaging;

import static java.util.Objects.requireNonNull;
import static java.util.stream.Collectors.toMap;

import com.butaca.messaging.OutgoingMessages.Route;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.modulith.events.EventExternalizationConfiguration;
import org.springframework.modulith.events.RoutingTarget;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** What {@code spring-modulith-events-kafka} asks about each message: if it leaves, to where and how. */
final class OutgoingRoutes {

    /** Every change of a message is compatible, so there is only one version. */
    private static final int SCHEMA_VERSION = 1;

    private final Map<Class<?>, Destination> destinations;
    private final JsonMapper json;

    OutgoingRoutes(List<OutgoingMessages> outgoing, JsonMapper json) {
        // Fails if one type goes to two topics
        this.destinations = outgoing.stream()
                .flatMap(messages -> messages.routes().stream().map(route -> new Destination(messages.topic(), route)))
                .collect(toMap(destination -> destination.route().javaType(), destination -> destination));
        this.json = json;
    }

    /** @param routes read with the first message, because Spring asks for this before the rest exists */
    static EventExternalizationConfiguration asConfiguration(Supplier<OutgoingRoutes> routes) {
        return EventExternalizationConfiguration.externalizing()
                .select(message -> routes.get().destinations.containsKey(message.getClass()))
                .mapping(message -> routes.get().write(message))
                .routeAll(message -> RoutingTarget.forTarget(
                                routes.get().destinationOf(message).topic())
                        .withoutKey())
                .build();
    }

    /** All as bytes. A text would go out as JSON, and with another header that has its Java type. */
    private Message<byte[]> write(Object message) {
        var route = destinationOf(message).route();
        var headers = route.headersOf(message);
        return MessageBuilder.withPayload(json(message))
                .setHeader(KafkaHeaders.KEY, KafkaHeader.bytes(route.keyOf(message)))
                .setHeader(KafkaHeader.MESSAGE_ID.key(), KafkaHeader.bytes(headers.messageId()))
                .setHeader(KafkaHeader.MESSAGE_TYPE.key(), KafkaHeader.bytes(route.type()))
                .setHeader(KafkaHeader.SCHEMA_VERSION.key(), KafkaHeader.bytes(SCHEMA_VERSION))
                .setHeader(KafkaHeader.OCCURRED_AT.key(), KafkaHeader.bytes(headers.occurredAt()))
                .setHeader(KafkaHeader.CORRELATION_ID.key(), KafkaHeader.bytes(headers.correlationId()))
                .build();
    }

    private byte[] json(Object message) {
        try {
            return json.writeValueAsBytes(message);
        } catch (JacksonException e) {
            // Without the cause: Modulith writes the text of the exception in the logs
            throw new IllegalStateException("A message cannot be written as JSON: " + Failure.describe(e));
        }
    }

    private Destination destinationOf(Object message) {
        return requireNonNull(destinations.get(message.getClass()));
    }

    private record Destination(String topic, Route<?> route) {}
}
