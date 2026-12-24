package com.butaca.contracts.booking;

import static java.util.Objects.requireNonNull;

import com.butaca.contracts.MessageHeaders;
import com.butaca.shared.OrderId;
import com.butaca.shared.ShowId;

/** Asks Payments to make sure that this order is never charged. */
public record VoidPayment(MessageHeaders headers, OrderId orderId, ShowId showId) {

    public VoidPayment {
        requireNonNull(headers);
        requireNonNull(orderId);
        requireNonNull(showId);
    }
}
