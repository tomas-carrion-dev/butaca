package com.butaca.contracts.payments;

import static java.util.Objects.requireNonNull;

import com.butaca.contracts.MessageHeaders;
import com.butaca.shared.OrderId;

/** The provider rejected the payment. Nothing was reserved. */
public record PaymentDeclined(MessageHeaders headers, OrderId orderId) {

    public PaymentDeclined {
        requireNonNull(headers);
        requireNonNull(orderId);
    }
}
