package com.butaca.core.payments.application;

import com.butaca.core.payments.domain.PaymentStatus;
import com.butaca.shared.OrderId;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** @param authorizationId null until the provider authorizes it */
public record Payment(
        UUID id,
        OrderId order,
        UUID correlationId,
        PaymentStatus status,
        @Nullable UUID authorizationId) {

    Payment withStatus(PaymentStatus next) {
        return new Payment(id, order, correlationId, next, authorizationId);
    }

    Payment withAuthorization(UUID authorization) {
        return new Payment(id, order, correlationId, status, authorization);
    }

    UUID requiredAuthorization() {
        return Objects.requireNonNull(authorizationId, "The payment was never authorized");
    }
}
