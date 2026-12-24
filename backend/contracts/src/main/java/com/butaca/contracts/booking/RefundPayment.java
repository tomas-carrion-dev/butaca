package com.butaca.contracts.booking;

import com.butaca.contracts.MessageHeaders;
import com.butaca.shared.OrderId;
import com.butaca.shared.ShowId;

/** Asks Payments to return the captured payment in full. */
public record RefundPayment(MessageHeaders headers, OrderId orderId, ShowId showId) {}
