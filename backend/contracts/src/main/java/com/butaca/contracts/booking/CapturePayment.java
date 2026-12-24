package com.butaca.contracts.booking;

import com.butaca.contracts.MessageHeaders;
import com.butaca.shared.OrderId;
import com.butaca.shared.ShowId;

/** Asks Payments to charge the authorized funds. */
public record CapturePayment(MessageHeaders headers, OrderId orderId, ShowId showId) {}
