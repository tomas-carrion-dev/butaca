package com.butaca.contracts.payments;

import static java.util.Objects.requireNonNull;

import com.butaca.contracts.MessageHeaders;
import com.butaca.shared.OrderId;

/** The captured payment was returned in full. */
public record PaymentRefunded(MessageHeaders headers, OrderId orderId) {

    public PaymentRefunded {
        requireNonNull(headers);
        requireNonNull(orderId);
    }
}
