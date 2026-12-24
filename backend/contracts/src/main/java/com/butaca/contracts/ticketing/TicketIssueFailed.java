package com.butaca.contracts.ticketing;

import static java.util.Objects.requireNonNull;

import com.butaca.contracts.MessageHeaders;
import com.butaca.shared.OrderId;

/** The tickets can definitively not be issued, so the order must be refunded. */
public record TicketIssueFailed(MessageHeaders headers, OrderId orderId) {

    public TicketIssueFailed {
        requireNonNull(headers);
        requireNonNull(orderId);
    }
}
