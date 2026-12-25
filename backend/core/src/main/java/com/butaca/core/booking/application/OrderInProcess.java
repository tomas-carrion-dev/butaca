package com.butaca.core.booking.application;

import com.butaca.core.booking.domain.HoldId;
import com.butaca.core.booking.domain.OrderState;
import com.butaca.shared.BuyerId;
import com.butaca.shared.OrderId;
import com.butaca.shared.ShowId;
import java.util.UUID;

/**
 * What is needed to move an order.
 *
 * @param version the one that was read. The order only moves if it is still the same
 * @param correlationId goes in every message of the purchase
 */
public record OrderInProcess(
        OrderId id, HoldId hold, BuyerId buyer, ShowId show, OrderState state, int version, UUID correlationId) {}
