package com.butaca.core.payments.infrastructure;

import com.butaca.contracts.MessageHeaders;
import com.butaca.contracts.booking.AuthorizePayment;
import com.butaca.contracts.booking.CapturePayment;
import com.butaca.contracts.booking.RefundPayment;
import com.butaca.contracts.booking.VoidPayment;
import com.butaca.core.payments.application.FulfilCommand;
import com.butaca.core.payments.application.PaymentOrder;
import com.butaca.core.payments.application.Purchase;
import com.butaca.shared.OrderId;
import com.butaca.shared.ShowId;
import org.springframework.stereotype.Component;

/**
 * The order and the operation identify each attempt, so the id of the message is not saved. When a method
 * returns, the attempt is in the database and the command counts as handled.
 */
@Component
class PaymentCommandListener {

    private final FulfilCommand fulfilCommand;

    PaymentCommandListener(FulfilCommand fulfilCommand) {
        this.fulfilCommand = fulfilCommand;
    }

    void on(AuthorizePayment message) {
        fulfilCommand.authorize(
                order(message.headers(), message.orderId(), message.showId()),
                new Purchase(message.orderId(), message.amount(), message.paymentToken()));
    }

    void on(CapturePayment message) {
        fulfilCommand.capture(order(message.headers(), message.orderId(), message.showId()));
    }

    void on(VoidPayment message) {
        fulfilCommand.voidPayment(order(message.headers(), message.orderId(), message.showId()));
    }

    void on(RefundPayment message) {
        fulfilCommand.refund(order(message.headers(), message.orderId(), message.showId()));
    }

    private static PaymentOrder order(MessageHeaders headers, OrderId order, ShowId show) {
        return new PaymentOrder(order, show, headers.correlationId());
    }
}
