package com.butaca.core.booking.application;

import com.butaca.core.booking.application.Orders.Insertion.Inserted;
import com.butaca.core.booking.application.Orders.Insertion.KeyInProgress;
import com.butaca.core.booking.application.Orders.Insertion.KeyTaken;
import com.butaca.core.booking.application.Orders.NewOrder;
import com.butaca.core.booking.application.StartOrderResult.RequestInProgress;
import com.butaca.core.booking.application.StartOrderResult.Started;
import org.springframework.stereotype.Component;

/** Saves the order of a hold that is already locked, and asks for its payment in the same transaction. */
@Component
class CreateOrder {

    private final Orders orders;
    private final OrderMessages messages;
    private final BookingProperties properties;

    CreateOrder(Orders orders, OrderMessages messages, BookingProperties properties) {
        this.orders = orders;
        this.messages = messages;
        this.properties = properties;
    }

    StartOrderResult create(StartOrder.Request request) {
        var order = new NewOrder(
                request.buyer(),
                request.idempotencyKey(),
                request.hold(),
                request.hash(),
                request.attendees(),
                properties.orderDeadline());
        return switch (orders.insert(order)) {
            case Inserted(var reading, var correlationId) -> {
                messages.authorizePayment(reading, correlationId, request.paymentToken());
                yield new Started(reading);
            }
            // With the same key and another hold, so the two requests did not wait for each other before
            case KeyTaken(var earlier) -> request.answerFrom(earlier);
            case KeyInProgress() -> new RequestInProgress();
        };
    }
}
