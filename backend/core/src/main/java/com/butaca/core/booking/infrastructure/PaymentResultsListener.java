package com.butaca.core.booking.infrastructure;

import com.butaca.contracts.MessageHeaders;
import com.butaca.contracts.payments.PaymentAuthorized;
import com.butaca.contracts.payments.PaymentCaptureFailed;
import com.butaca.contracts.payments.PaymentCaptured;
import com.butaca.contracts.payments.PaymentDeclined;
import com.butaca.contracts.payments.PaymentRefunded;
import com.butaca.contracts.payments.PaymentUnavailable;
import com.butaca.contracts.payments.PaymentVoided;
import com.butaca.core.booking.application.ApplyOrderMessage;
import com.butaca.core.booking.application.Orders.ReceivedMessage;
import com.butaca.core.booking.domain.OrderMessage;
import com.butaca.shared.OrderId;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/** Tells an order what Payments answered. */
@Component
class PaymentResultsListener {

    private final ApplyOrderMessage applyOrderMessage;

    PaymentResultsListener(ApplyOrderMessage applyOrderMessage) {
        this.applyOrderMessage = applyOrderMessage;
    }

    @ApplicationModuleListener
    void on(PaymentAuthorized message) {
        apply(message.headers(), message.orderId(), OrderMessage.PAYMENT_AUTHORIZED);
    }

    @ApplicationModuleListener
    void on(PaymentDeclined message) {
        apply(message.headers(), message.orderId(), OrderMessage.PAYMENT_DECLINED);
    }

    @ApplicationModuleListener
    void on(PaymentUnavailable message) {
        apply(message.headers(), message.orderId(), OrderMessage.PAYMENT_UNAVAILABLE);
    }

    @ApplicationModuleListener
    void on(PaymentCaptured message) {
        apply(message.headers(), message.orderId(), OrderMessage.PAYMENT_CAPTURED);
    }

    @ApplicationModuleListener
    void on(PaymentCaptureFailed message) {
        apply(message.headers(), message.orderId(), OrderMessage.PAYMENT_CAPTURE_FAILED);
    }

    @ApplicationModuleListener
    void on(PaymentVoided message) {
        apply(message.headers(), message.orderId(), OrderMessage.PAYMENT_VOIDED);
    }

    @ApplicationModuleListener
    void on(PaymentRefunded message) {
        apply(message.headers(), message.orderId(), OrderMessage.PAYMENT_REFUNDED);
    }

    private void apply(MessageHeaders headers, OrderId order, OrderMessage type) {
        applyOrderMessage.apply(new ReceivedMessage(headers.messageId(), order, type, headers.correlationId()));
    }
}
