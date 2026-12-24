package com.butaca.contracts.payments;

import static java.util.Objects.requireNonNull;

import com.butaca.contracts.MessageHeaders;
import com.butaca.shared.OrderId;

/** The funds are reserved, not charged. */
public record PaymentAuthorized(MessageHeaders headers, OrderId orderId) {

    public PaymentAuthorized {
        requireNonNull(headers);
        requireNonNull(orderId);
    }
}
