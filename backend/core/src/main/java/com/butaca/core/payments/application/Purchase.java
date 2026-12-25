package com.butaca.core.payments.application;

import com.butaca.shared.Money;
import com.butaca.shared.OrderId;

/** @param paymentToken only for the provider. It is never saved */
public record Purchase(OrderId order, Money amount, String paymentToken) {

    /** Leaves the token out, because payment details are never logged. */
    @Override
    public String toString() {
        return "Purchase[order=%s, amount=%s]".formatted(order, amount);
    }
}
