package com.butaca.shared;

import java.util.Objects;
import java.util.UUID;

/** Identifies an organizer. It is the identifier of their account in the identity provider. */
public record OrganizerId(UUID value) {

    public OrganizerId {
        Objects.requireNonNull(value);
    }
}
