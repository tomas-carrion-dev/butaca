package com.butaca.core.booking.domain;

import java.util.Objects;
import java.util.UUID;

/** Identifies a hold. */
public record HoldId(UUID value) {

    public HoldId {
        Objects.requireNonNull(value);
    }
}
