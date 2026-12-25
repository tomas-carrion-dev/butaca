package com.butaca.core.payments.infrastructure;

import com.butaca.contracts.booking.AuthorizePayment;
import com.butaca.contracts.booking.CapturePayment;
import com.butaca.contracts.booking.RefundPayment;
import com.butaca.contracts.booking.VoidPayment;
import com.butaca.core.payments.application.FulfilCommand;
import com.butaca.core.payments.application.PaymentOrder;
import com.butaca.core.payments.application.Purchase;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Not with {@code @ApplicationModuleListener}: it would keep a transaction open during the call to the
 * provider. The order and the operation identify each attempt, so the id of the message is not saved.
 */
@Component
class PaymentCommandListener {

    private final FulfilCommand fulfilCommand;

    PaymentCommandListener(FulfilCommand fulfilCommand) {
        this.fulfilCommand = fulfilCommand;
    }

    @Async
    @TransactionalEventListener
    void on(AuthorizePayment message) {
        fulfilCommand.authorize(
                new PaymentOrder(
                        message.orderId(), message.showId(), message.headers().correlationId()),
                new Purchase(message.orderId(), message.amount(), message.paymentToken()));
    }

    @Async
    @TransactionalEventListener
    void on(CapturePayment message) {
        fulfilCommand.capture(message.orderId());
    }

    @Async
    @TransactionalEventListener
    void on(VoidPayment message) {
        fulfilCommand.voidPayment(new PaymentOrder(
                message.orderId(), message.showId(), message.headers().correlationId()));
    }

    @Async
    @TransactionalEventListener
    void on(RefundPayment message) {
        fulfilCommand.refund(message.orderId());
    }
}
