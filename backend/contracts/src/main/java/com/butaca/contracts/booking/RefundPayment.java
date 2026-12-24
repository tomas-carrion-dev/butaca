package com.butaca.contracts.booking;

import static java.util.Objects.requireNonNull;

import com.butaca.contracts.MessageHeaders;
import com.butaca.shared.OrderId;
import com.butaca.shared.ShowId;

/** Asks Payments to return the captured payment in full. */
public record RefundPayment(MessageHeaders headers, OrderId orderId, ShowId showId) {

    public RefundPayment {
        requireNonNull(headers);
        requireNonNull(orderId);
        requireNonNull(showId);
    }
}
