package com.butaca.provider.infrastructure.http;

import com.butaca.provider.domain.DeclineReason;
import com.butaca.provider.domain.Operation;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** @param reason only if it was declined */
record OperationDetails(
        UUID operationId,
        UUID authorizationId,
        Status status,
        @Nullable DeclineReason reason) {

    enum Status {
        APPROVED,
        DECLINED
    }

    static OperationDetails of(Operation operation) {
        return new OperationDetails(
                operation.id(),
                operation.authorizationId(),
                operation.isApproved() ? Status.APPROVED : Status.DECLINED,
                operation.declineReason());
    }
}
