package com.butaca.shared;

import java.util.Objects;
import java.util.UUID;

/** Identifies a section of a show. */
public record SectionId(UUID value) {

    public SectionId {
        Objects.requireNonNull(value);
    }
}
