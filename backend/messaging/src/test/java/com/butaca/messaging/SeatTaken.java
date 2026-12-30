package com.butaca.messaging;

import static java.util.Objects.requireNonNull;

import com.butaca.contracts.MessageHeaders;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** An invented message. Its text form shows the name on purpose, so a log that has the message is found. */
record SeatTaken(
        MessageHeaders headers,
        UUID seat,
        String attendee,
        @Nullable String note) {

    static final String SECRET = "Fictional Attendee";

    SeatTaken {
        requireNonNull(headers);
        requireNonNull(seat);
        requireNonNull(attendee);
    }

    static SeatTaken any() {
        var headers =
                new MessageHeaders(UUID.randomUUID(), Instant.parse("2026-12-29T18:30:00.123456Z"), UUID.randomUUID());
        return new SeatTaken(headers, UUID.randomUUID(), SECRET, null);
    }

    UUID id() {
        return headers.messageId();
    }
}
