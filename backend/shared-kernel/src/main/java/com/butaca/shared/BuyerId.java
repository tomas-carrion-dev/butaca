package com.butaca.shared;

import java.util.Objects;
import java.util.UUID;

/** Identifies a buyer. It is the identifier of their account in the identity provider. */
public record BuyerId(UUID value) {

    public BuyerId {
        Objects.requireNonNull(value);
    }
}
