package com.butaca.provider.application;

import com.butaca.provider.domain.OperationType;
import com.butaca.provider.domain.Purchase;
import java.util.UUID;

/** What the merchant asks for, with its idempotency key. */
public sealed interface OperationRequest {

    UUID key();

    OperationType type();

    record Authorize(UUID key, Purchase purchase) implements OperationRequest {

        @Override
        public OperationType type() {
            return OperationType.AUTHORIZE;
        }
    }

    record Capture(UUID key, UUID authorizationId) implements FollowUp {

        @Override
        public OperationType type() {
            return OperationType.CAPTURE;
        }
    }

    record Void(UUID key, UUID authorizationId) implements FollowUp {

        @Override
        public OperationType type() {
            return OperationType.VOID;
        }
    }

    record Refund(UUID key, UUID authorizationId) implements FollowUp {

        @Override
        public OperationType type() {
            return OperationType.REFUND;
        }
    }

    /** An operation on an earlier authorization, always for its whole amount. */
    sealed interface FollowUp extends OperationRequest {

        UUID authorizationId();
    }
}
