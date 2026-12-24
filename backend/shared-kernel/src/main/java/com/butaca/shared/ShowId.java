package com.butaca.shared;

import java.util.Objects;
import java.util.UUID;

/** Identifies a show. */
public record ShowId(UUID value) {

    public ShowId {
        Objects.requireNonNull(value);
    }
}
