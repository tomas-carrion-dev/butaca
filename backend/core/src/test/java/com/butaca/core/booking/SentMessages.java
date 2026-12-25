package com.butaca.core.booking;

import com.butaca.contracts.booking.AuthorizePayment;
import com.butaca.contracts.booking.CapturePayment;
import com.butaca.contracts.booking.OrderConfirmed;
import com.butaca.contracts.booking.RefundPayment;
import com.butaca.contracts.booking.VoidPayment;
import com.butaca.shared.OrderId;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ConcurrentMap;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.modulith.events.ApplicationModuleListener;

/**
 * Keeps what Booking sent, in the place of Payments. Its listeners are asynchronous like the real
 * ones: a synchronous one would ask for a second connection while its publisher keeps the first.
 */
@TestComponent
public class SentMessages {

    private final ConcurrentMap<OrderId, Queue<Object>> sent = new ConcurrentHashMap<>();

    @ApplicationModuleListener
    void on(AuthorizePayment message) {
        add(message.orderId(), message);
    }

    @ApplicationModuleListener
    void on(CapturePayment message) {
        add(message.orderId(), message);
    }

    @ApplicationModuleListener
    void on(VoidPayment message) {
        add(message.orderId(), message);
    }

    @ApplicationModuleListener
    void on(RefundPayment message) {
        add(message.orderId(), message);
    }

    @ApplicationModuleListener
    void on(OrderConfirmed message) {
        add(message.orderId(), message);
    }

    private void add(OrderId order, Object message) {
        sent.computeIfAbsent(order, _ -> new ConcurrentLinkedQueue<>()).add(message);
    }

    /** In no particular order. Complete only after {@link OrderScenario#awaitDelivery}. */
    public List<Object> of(OrderId order) {
        return List.copyOf(sent.getOrDefault(order, new ConcurrentLinkedQueue<>()));
    }

    public <T> List<T> of(OrderId order, Class<T> type) {
        return of(order).stream().filter(type::isInstance).map(type::cast).toList();
    }
}
