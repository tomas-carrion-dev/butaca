package com.butaca.core.booking.infrastructure;

import com.butaca.contracts.MessageHeaders;
import com.butaca.contracts.booking.AuthorizePayment;
import com.butaca.contracts.booking.CapturePayment;
import com.butaca.contracts.booking.ConfirmedTicket;
import com.butaca.contracts.booking.OrderConfirmed;
import com.butaca.contracts.booking.RefundPayment;
import com.butaca.contracts.booking.VoidPayment;
import com.butaca.core.booking.application.OrderInProcess;
import com.butaca.core.booking.application.OrderMessages;
import com.butaca.core.booking.application.OrderReading;
import com.butaca.core.booking.application.PaidOrder;
import com.butaca.core.booking.domain.Seat;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
class PublishedOrderMessages implements OrderMessages {

    private final ApplicationEventPublisher events;
    private final JdbcClient jdbc;

    PublishedOrderMessages(ApplicationEventPublisher events, JdbcClient jdbc) {
        this.events = events;
        this.jdbc = jdbc;
    }

    @Override
    public void authorizePayment(OrderReading order, UUID correlationId, String paymentToken) {
        events.publishEvent(new AuthorizePayment(
                headers(correlationId), order.id(), order.show(), order.totalPrice(), paymentToken));
    }

    @Override
    public void capturePayment(OrderInProcess order) {
        events.publishEvent(new CapturePayment(headers(order.correlationId()), order.id(), order.show()));
    }

    @Override
    public void voidPayment(OrderInProcess order) {
        events.publishEvent(new VoidPayment(headers(order.correlationId()), order.id(), order.show()));
    }

    @Override
    public void refundPayment(OrderInProcess order) {
        events.publishEvent(new RefundPayment(headers(order.correlationId()), order.id(), order.show()));
    }

    @Override
    public void confirmOrder(OrderInProcess order, PaidOrder paid) {
        events.publishEvent(new OrderConfirmed(
                headers(order.correlationId()),
                order.id(),
                order.buyer(),
                order.show(),
                paid.showTitle(),
                paid.venue(),
                paid.startsAt(),
                paid.sectionName(),
                tickets(paid)));
    }

    /** The first attendee has the first seat, and so on. */
    private static List<ConfirmedTicket> tickets(PaidOrder paid) {
        var attendees = paid.attendees();
        var seats = paid.seats();
        return IntStream.range(0, attendees.size())
                .mapToObj(place ->
                        new ConfirmedTicket(attendees.get(place), seats.isEmpty() ? null : seat(seats.get(place))))
                .toList();
    }

    private static com.butaca.contracts.Seat seat(Seat seat) {
        return new com.butaca.contracts.Seat(seat.id(), seat.row(), seat.number());
    }

    /** The database gives the id and the time, as for everything else that Booking saves. */
    private MessageHeaders headers(UUID correlationId) {
        return jdbc.sql("SELECT uuidv7() AS message_id, now() AS occurred_at")
                .query((row, _) -> new MessageHeaders(
                        row.getObject("message_id", UUID.class),
                        row.getTimestamp("occurred_at").toInstant(),
                        correlationId))
                .single();
    }
}
