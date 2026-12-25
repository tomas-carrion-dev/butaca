package com.butaca.core.booking.application;

import com.butaca.core.booking.application.Orders.ReceivedMessage;
import com.butaca.core.booking.domain.OrderTransition.Ignored;
import com.butaca.core.booking.domain.OrderTransition.Moved;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Moves an order with what Payments or Ticketing said. The message, the new state and everything it
 * produces are saved together or not at all.
 */
@Service
public class ApplyOrderMessage {

    private static final Logger LOG = LoggerFactory.getLogger(ApplyOrderMessage.class);

    private final Orders orders;
    private final PerformOrderAction performAction;

    ApplyOrderMessage(Orders orders, PerformOrderAction performAction) {
        this.orders = orders;
        this.performAction = performAction;
    }

    @Transactional
    public void apply(ReceivedMessage message) {
        var order = orders.findInProcess(message.order());
        if (order.isEmpty()) {
            // Not an exception: the message would be delivered again and again, and never have an order
            LOG.error(
                    "Message {} of type {} is for order {}, which does not exist. Correlation id {}",
                    message.id(),
                    message.type(),
                    message.order().value(),
                    message.correlationId());
            return;
        }
        if (orders.saveMessage(message)) {
            move(order.get(), message);
        }
    }

    /**
     * Another message can move the order between the read and the change. Then this one is judged
     * again, with the new state. It ends, because an order never goes back to an earlier state.
     */
    private void move(OrderInProcess read, ReceivedMessage message) {
        var order = read;
        while (!decide(order, message)) {
            order = orders.findInProcess(message.order()).orElseThrow();
        }
    }

    /** False if the order was no longer in the state that was read. */
    private boolean decide(OrderInProcess order, ReceivedMessage message) {
        return switch (order.state().on(message.type())) {
            case Ignored() -> true;
            case Moved moved -> moveTo(moved, order, message);
        };
    }

    private boolean moveTo(Moved moved, OrderInProcess order, ReceivedMessage message) {
        if (!orders.move(order, moved.state())) {
            return false;
        }
        orders.markApplied(message);
        moved.actions().forEach(action -> performAction.perform(action, order));
        return true;
    }
}
