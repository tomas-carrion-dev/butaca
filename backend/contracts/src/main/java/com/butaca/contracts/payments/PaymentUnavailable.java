package com.butaca.contracts.payments;

import com.butaca.contracts.MessageHeaders;
import com.butaca.shared.OrderId;

/** No provider processed the request. It never means that the outcome is unknown. */
public record PaymentUnavailable(MessageHeaders headers, OrderId orderId) {}
