package com.butaca.contracts.payments;

import com.butaca.contracts.MessageHeaders;
import com.butaca.shared.OrderId;

/** The captured payment was returned in full. */
public record PaymentRefunded(MessageHeaders headers, OrderId orderId) {}
