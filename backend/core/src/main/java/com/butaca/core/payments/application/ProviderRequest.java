package com.butaca.core.payments.application;

import com.butaca.core.payments.domain.Operation;
import java.util.UUID;

/** What is sent to the provider. */
public sealed interface ProviderRequest {

    /** The id of the attempt. The provider answers the same to a repeated one. */
    UUID key();

    Operation operation();

    record Authorize(UUID key, Purchase purchase) implements ProviderRequest {

        @Override
        public Operation operation() {
            return Operation.AUTHORIZE;
        }
    }

    /** Captures, voids or refunds funds that were authorized. */
    record FollowUp(UUID key, Operation operation, UUID authorizationId) implements ProviderRequest {

        public FollowUp {
            if (operation == Operation.AUTHORIZE) {
                throw new IllegalArgumentException("An authorization follows nothing");
            }
        }
    }
}
