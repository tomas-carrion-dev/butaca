package com.butaca.provider.domain;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * An operation that was processed. Its result never changes.
 *
 * @param declineReason null if it was approved
 */
public record Operation(
        UUID id,
        OperationType type,
        UUID authorizationId,
        @Nullable DeclineReason declineReason) {

    public boolean isApproved() {
        return declineReason == null;
    }
}
