package com.butaca.contracts.booking;

import static java.util.Objects.requireNonNull;

import com.butaca.contracts.MessageHeaders;
import com.butaca.shared.OrderId;
import com.butaca.shared.ShowId;

/** Asks Payments to charge the authorized funds. */
public record CapturePayment(MessageHeaders headers, OrderId orderId, ShowId showId) {

    public CapturePayment {
        requireNonNull(headers);
        requireNonNull(orderId);
        requireNonNull(showId);
    }
}
