package com.butaca.core.payments.application;

import com.butaca.core.payments.application.ProviderRequest.FollowUp;
import java.util.UUID;

/** An unresolved attempt whose check is due. */
public sealed interface DueAttempt {

    UUID key();

    /**
     * An authorization. The token is not saved, so it can only be asked for.
     *
     * @param arrivalOver there is no time left for the request to be processed
     */
    record Lookup(UUID key, boolean arrivalOver) implements DueAttempt {}

    /** The same request with the same key: the provider answers what it did, or does it now. */
    record Repetition(FollowUp request) implements DueAttempt {

        @Override
        public UUID key() {
            return request.key();
        }
    }
}
