package com.butaca.shared;

import java.util.Objects;
import java.util.UUID;

/** Identifies a seat of a numbered section. */
public record SeatId(UUID value) {

    public SeatId {
        Objects.requireNonNull(value);
    }
}
