package com.butaca.core.ticketing.application;

import java.util.Objects;
import java.util.UUID;

/** Identifies a ticket. */
public record TicketId(UUID value) {

    public TicketId {
        Objects.requireNonNull(value);
    }
}
