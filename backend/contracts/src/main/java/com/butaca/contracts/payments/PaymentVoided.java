package com.butaca.contracts.payments;

import static java.util.Objects.requireNonNull;

import com.butaca.contracts.MessageHeaders;
import com.butaca.shared.OrderId;

/** Nothing was charged and nothing can be charged any more. */
public record PaymentVoided(MessageHeaders headers, OrderId orderId) {

    public PaymentVoided {
        requireNonNull(headers);
        requireNonNull(orderId);
    }
}
