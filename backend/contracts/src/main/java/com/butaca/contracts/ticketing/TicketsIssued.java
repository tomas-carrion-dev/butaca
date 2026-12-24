package com.butaca.contracts.ticketing;

import com.butaca.contracts.MessageHeaders;
import com.butaca.shared.OrderId;

/** Every ticket of the order exists. */
public record TicketsIssued(MessageHeaders headers, OrderId orderId) {}
