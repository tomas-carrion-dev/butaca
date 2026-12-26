package com.butaca.contracts.payments;

import static java.util.Objects.requireNonNull;

import com.butaca.contracts.MessageHeaders;
import com.butaca.shared.OrderId;

/** The charge definitively failed. The authorization may still exist. */
public record PaymentCaptureFailed(MessageHeaders headers, OrderId orderId) {

    public PaymentCaptureFailed {
        requireNonNull(headers);
        requireNonNull(orderId);
    }
}
