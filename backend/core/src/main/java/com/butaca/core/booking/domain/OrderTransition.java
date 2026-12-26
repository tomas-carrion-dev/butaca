package com.butaca.core.booking.domain;

import java.util.List;

/** What a message does to an order. */
public sealed interface OrderTransition {

    /** @param actions in the order in which they must be done */
    record Moved(OrderState state, List<OrderAction> actions) implements OrderTransition {

        public Moved {
            actions = List.copyOf(actions);
        }
    }

    /** The message is repeated, late or does not match the state. */
    record Ignored() implements OrderTransition {}
}
