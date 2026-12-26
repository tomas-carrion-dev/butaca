package com.butaca.core.invariants;

import com.butaca.contracts.MessageHeaders;
import com.butaca.contracts.booking.AuthorizePayment;
import com.butaca.contracts.booking.CapturePayment;
import com.butaca.contracts.booking.OrderConfirmed;
import com.butaca.contracts.booking.RefundPayment;
import com.butaca.contracts.booking.VoidPayment;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.events.ApplicationModuleListener;

/**
 * Sends some of the messages of Booking again, with another id. With the same one, two deliveries that end at
 * the same time leave a publication of Modulith 2.2 open for ever.
 */
@TestComponent
class RepeatedCommands {

    private static final int ONE_IN = 4;

    private final ApplicationEventPublisher events;
    private final AtomicInteger repeated = new AtomicInteger();

    RepeatedCommands(ApplicationEventPublisher events) {
        this.events = events;
    }

    int repeated() {
        return repeated.get();
    }

    @ApplicationModuleListener
    void on(AuthorizePayment message) {
        repeat(new AuthorizePayment(
                another(message.headers()),
                message.orderId(),
                message.showId(),
                message.amount(),
                message.paymentToken()));
    }

    @ApplicationModuleListener
    void on(CapturePayment message) {
        repeat(new CapturePayment(another(message.headers()), message.orderId(), message.showId()));
    }

    @ApplicationModuleListener
    void on(VoidPayment message) {
        repeat(new VoidPayment(another(message.headers()), message.orderId(), message.showId()));
    }

    @ApplicationModuleListener
    void on(RefundPayment message) {
        repeat(new RefundPayment(another(message.headers()), message.orderId(), message.showId()));
    }

    @ApplicationModuleListener
    void on(OrderConfirmed message) {
        repeat(new OrderConfirmed(
                another(message.headers()),
                message.orderId(),
                message.buyerId(),
                message.showId(),
                message.showTitle(),
                message.venue(),
                message.startsAt(),
                message.sectionName(),
                message.tickets()));
    }

    private static MessageHeaders another(MessageHeaders headers) {
        return new MessageHeaders(UUID.randomUUID(), headers.occurredAt(), headers.correlationId());
    }

    private void repeat(Object message) {
        if (ThreadLocalRandom.current().nextInt(ONE_IN) == 0) {
            events.publishEvent(message);
            repeated.incrementAndGet();
        }
    }
}
