package com.butaca.contracts.ticketing;

import static java.util.Objects.requireNonNull;

import com.butaca.contracts.MessageHeaders;
import com.butaca.shared.OrderId;

/** Every ticket of the order exists. */
public record TicketsIssued(MessageHeaders headers, OrderId orderId) {

    public TicketsIssued {
        requireNonNull(headers);
        requireNonNull(orderId);
    }
}
