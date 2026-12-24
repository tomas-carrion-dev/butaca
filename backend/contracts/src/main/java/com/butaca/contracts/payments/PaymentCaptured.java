package com.butaca.contracts.payments;

import com.butaca.contracts.MessageHeaders;
import com.butaca.shared.OrderId;

/** The buyer was charged. */
public record PaymentCaptured(MessageHeaders headers, OrderId orderId) {}
