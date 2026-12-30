package com.butaca.messaging;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.util.Optional;
import java.util.UUID;
import org.apache.kafka.common.header.Headers;
import org.jspecify.annotations.Nullable;
import org.slf4j.MDC;

/** The headers of a message in Kafka. Their values are plain text. */
enum KafkaHeader {
    MESSAGE_ID("message-id"),
    MESSAGE_TYPE("message-type"),
    SCHEMA_VERSION("schema-version"),
    OCCURRED_AT("occurred-at"),
    CORRELATION_ID("correlation-id"),

    /** Only in a dead-letter topic: where the message was, and what failed. */
    DEAD_LETTER_TOPIC("dlq-topic"),
    DEAD_LETTER_PARTITION("dlq-partition"),
    DEAD_LETTER_OFFSET("dlq-offset"),
    DEAD_LETTER_ERROR("dlq-error");

    /** The same key as in the logs of the HTTP requests. */
    private static final String LOG_KEY = "correlationId";

    private final String key;

    KafkaHeader(String key) {
        this.key = key;
    }

    String key() {
        return key;
    }

    void addTo(Headers headers, Object value) {
        headers.add(key, bytes(value));
    }

    static boolean isOfDeadLetters(String key) {
        return key.startsWith("dlq-");
    }

    static byte[] bytes(Object value) {
        return value.toString().getBytes(UTF_8);
    }

    @Nullable String textIn(Headers headers) {
        var header = headers.lastHeader(key);
        return header == null || header.value() == null ? null : new String(header.value(), UTF_8);
    }

    /** Only if it is an identifier, because it goes to the logs and anything could come in a header. */
    Optional<UUID> idIn(Headers headers) {
        try {
            return Optional.ofNullable(textIn(headers)).map(UUID::fromString);
        } catch (IllegalArgumentException _) {
            return Optional.empty();
        }
    }

    /** Until it is closed, the logs of this thread have the correlation id of the message. */
    static LogContext logContext(Headers headers) {
        return CORRELATION_ID
                .idIn(headers)
                .<LogContext>map(id -> MDC.putCloseable(LOG_KEY, id.toString())::close)
                .orElse(() -> {});
    }

    interface LogContext extends AutoCloseable {

        @Override
        void close();
    }
}
