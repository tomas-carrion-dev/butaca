package com.butaca.contracts.payments;

import com.butaca.contracts.MessageHeaders;
import com.butaca.shared.OrderId;

/** The charge definitively failed. The authorization may still exist. */
public record PaymentCaptureFailed(MessageHeaders headers, OrderId orderId) {}
