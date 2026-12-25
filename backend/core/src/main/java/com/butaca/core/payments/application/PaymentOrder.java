package com.butaca.core.payments.application;

import com.butaca.shared.OrderId;
import com.butaca.shared.ShowId;
import java.util.UUID;

/** The order that a payment belongs to. */
public record PaymentOrder(OrderId id, ShowId show, UUID correlationId) {}
