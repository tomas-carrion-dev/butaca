package com.butaca.core.payments;

import com.butaca.contracts.MessageHeaders;
import com.butaca.contracts.payments.PaymentAuthorized;
import com.butaca.contracts.payments.PaymentCaptureFailed;
import com.butaca.contracts.payments.PaymentCaptured;
import com.butaca.contracts.payments.PaymentDeclined;
import com.butaca.contracts.payments.PaymentRefunded;
import com.butaca.contracts.payments.PaymentUnavailable;
import com.butaca.contracts.payments.PaymentVoided;
import com.butaca.core.payments.domain.PaymentResult;
import com.butaca.shared.OrderId;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.modulith.events.ApplicationModuleListener;

/** Keeps the messages of Payments, as Booking receives them. */
@TestComponent
class ReceivedResults {

    private final List<Received> received = new CopyOnWriteArrayList<>();

    record Received(MessageHeaders headers, OrderId order, PaymentResult result) {}

    List<Received> of(OrderId order) {
        return received.stream()
                .filter(message -> message.order().equals(order))
                .toList();
    }

    @ApplicationModuleListener
    void on(PaymentAuthorized message) {
        received.add(new Received(message.headers(), message.orderId(), PaymentResult.AUTHORIZED));
    }

    @ApplicationModuleListener
    void on(PaymentDeclined message) {
        received.add(new Received(message.headers(), message.orderId(), PaymentResult.DECLINED));
    }

    @ApplicationModuleListener
    void on(PaymentUnavailable message) {
        received.add(new Received(message.headers(), message.orderId(), PaymentResult.UNAVAILABLE));
    }

    @ApplicationModuleListener
    void on(PaymentCaptured message) {
        received.add(new Received(message.headers(), message.orderId(), PaymentResult.CAPTURED));
    }

    @ApplicationModuleListener
    void on(PaymentCaptureFailed message) {
        received.add(new Received(message.headers(), message.orderId(), PaymentResult.CAPTURE_FAILED));
    }

    @ApplicationModuleListener
    void on(PaymentVoided message) {
        received.add(new Received(message.headers(), message.orderId(), PaymentResult.VOIDED));
    }

    @ApplicationModuleListener
    void on(PaymentRefunded message) {
        received.add(new Received(message.headers(), message.orderId(), PaymentResult.REFUNDED));
    }
}
