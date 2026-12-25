package com.butaca.core.booking.application;

import java.util.UUID;

/** Port: what an order asks from the rest of the system. It is sent only if the transaction commits. */
public interface OrderMessages {

    /** @param paymentToken goes only in this message. Booking never saves it */
    void authorizePayment(OrderReading order, UUID correlationId, String paymentToken);

    void capturePayment(OrderInProcess order);

    void voidPayment(OrderInProcess order);

    void refundPayment(OrderInProcess order);

    void confirmOrder(OrderInProcess order, PaidOrder paid);
}
