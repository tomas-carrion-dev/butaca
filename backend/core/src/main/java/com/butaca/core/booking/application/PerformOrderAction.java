package com.butaca.core.booking.application;

import com.butaca.core.booking.domain.OrderAction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Does what an order needs after moving, in the transaction that moved it. The order is already
 * locked, and then come the hold, the allowance and the inventory.
 */
@Component
class PerformOrderAction {

    private static final Logger LOG = LoggerFactory.getLogger(PerformOrderAction.class);

    private final Orders orders;
    private final OrderedPlaces places;
    private final OrderMessages messages;

    PerformOrderAction(Orders orders, OrderedPlaces places, OrderMessages messages) {
        this.orders = orders;
        this.places = places;
        this.messages = messages;
    }

    void perform(OrderAction action, OrderInProcess order) {
        switch (action) {
            case REQUEST_CAPTURE -> messages.capturePayment(order);
            case REQUEST_VOID -> messages.voidPayment(order);
            case REQUEST_REFUND -> messages.refundPayment(order);
            case MARK_PLACES_SOLD -> places.sell(order.hold());
            case CONFIRM_ORDER -> confirm(order);
            case RETURN_HELD_PLACES -> places.giveBackLocked(order.hold());
            case RETURN_SOLD_PLACES -> places.giveBackSold(order.hold());
            case RAISE_ALERT ->
                LOG.error(
                        "The tickets of order {} of show {} cannot be issued, so it is being refunded."
                                + " Correlation id {}",
                        order.id().value(),
                        order.show().value(),
                        order.correlationId());
        }
    }

    private void confirm(OrderInProcess order) {
        messages.confirmOrder(order, orders.findPaid(order.id()).withSeats(places.seatsOf(order)));
    }
}
