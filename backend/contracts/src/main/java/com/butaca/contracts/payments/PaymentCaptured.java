package com.butaca.contracts.payments;

import static java.util.Objects.requireNonNull;

import com.butaca.contracts.MessageHeaders;
import com.butaca.shared.OrderId;

/** The buyer was charged. */
public record PaymentCaptured(MessageHeaders headers, OrderId orderId) {

    public PaymentCaptured {
        requireNonNull(headers);
        requireNonNull(orderId);
    }
}
