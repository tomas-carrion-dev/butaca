package com.butaca.core.ticketing;

import com.butaca.contracts.MessageHeaders;
import com.butaca.contracts.booking.ConfirmedTicket;
import com.butaca.contracts.booking.OrderConfirmed;
import com.butaca.core.ticketing.application.ConfirmedOrder;
import com.butaca.core.ticketing.application.ConfirmedOrder.NewTicket;
import com.butaca.core.ticketing.application.Seat;
import com.butaca.core.ticketing.application.ShowInfo;
import com.butaca.shared.BuyerId;
import com.butaca.shared.OrderId;
import com.butaca.shared.SeatId;
import com.butaca.shared.ShowId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** A paid order of its own buyer and show, unless the test says something else. */
public final class OrderBuilder {

    public static final Instant STARTS_AT = Instant.parse("2027-03-20T21:00:00Z");
    public static final String ATTENDEE = "Example Person";

    private final OrderId id = new OrderId(UUID.randomUUID());
    private final List<NewTicket> tickets = new ArrayList<>();
    private BuyerId buyer = new BuyerId(UUID.randomUUID());
    private ShowId show = new ShowId(UUID.randomUUID());

    public static OrderBuilder anOrder() {
        return new OrderBuilder();
    }

    public OrderBuilder buyer(BuyerId value) {
        buyer = value;
        return this;
    }

    public OrderBuilder show(ShowId value) {
        show = value;
        return this;
    }

    public OrderBuilder withoutSeats(int quantity) {
        for (int ticket = 0; ticket < quantity; ticket++) {
            tickets.add(new NewTicket(ATTENDEE, null));
        }
        return this;
    }

    /** One ticket for each seat, in this order. */
    public OrderBuilder seats(List<SeatId> seats) {
        seats.forEach(seat -> tickets.add(new NewTicket(ATTENDEE, new Seat(seat, "A", tickets.size() + 1))));
        return this;
    }

    public ConfirmedOrder build() {
        return new ConfirmedOrder(
                id, buyer, new ShowInfo(show, "Example Show", "Example Hall", STARTS_AT), "Stalls", tickets);
    }

    /** What Booking publishes for this order. */
    public static OrderConfirmed message(ConfirmedOrder order) {
        return new OrderConfirmed(
                new MessageHeaders(UUID.randomUUID(), Instant.parse("2026-12-24T18:30:00Z"), UUID.randomUUID()),
                order.id(),
                order.buyer(),
                order.show().id(),
                order.show().title(),
                order.show().venue(),
                order.show().startsAt(),
                order.sectionName(),
                order.tickets().stream().map(OrderBuilder::confirmedTicket).toList());
    }

    private static ConfirmedTicket confirmedTicket(NewTicket ticket) {
        var seat = ticket.seat();
        return new ConfirmedTicket(
                ticket.attendeeName(),
                seat == null ? null : new com.butaca.contracts.Seat(seat.id(), seat.row(), seat.number()));
    }
}
