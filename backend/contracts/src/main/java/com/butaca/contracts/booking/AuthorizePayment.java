package com.butaca.contracts.booking;

import static java.util.Objects.requireNonNull;

import com.butaca.contracts.MessageHeaders;
import com.butaca.shared.Money;
import com.butaca.shared.OrderId;
import com.butaca.shared.ShowId;

/**
 * Asks Payments to reserve the funds of an order, without charging them.
 *
 * @param paymentToken the provider's reference to a payment method. Never a card number
 */
public record AuthorizePayment(
        MessageHeaders headers, OrderId orderId, ShowId showId, Money amount, String paymentToken) {

    public AuthorizePayment {
        requireNonNull(headers);
        requireNonNull(orderId);
        requireNonNull(showId);
        requireNonNull(amount);
        requireNonNull(paymentToken);
    }

    /** Leaves the token out, because payment details are never logged. */
    @Override
    public String toString() {
        return "AuthorizePayment[headers=%s, orderId=%s, showId=%s, amount=%s]"
                .formatted(headers, orderId, showId, amount);
    }
}
