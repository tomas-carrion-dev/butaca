package com.butaca.core.ticketing.infrastructure;

import com.butaca.contracts.booking.ConfirmedTicket;
import com.butaca.contracts.booking.OrderConfirmed;
import com.butaca.core.ticketing.application.ConfirmedOrder;
import com.butaca.core.ticketing.application.ConfirmedOrder.NewTicket;
import com.butaca.core.ticketing.application.IssueTickets;
import com.butaca.core.ticketing.application.Seat;
import com.butaca.core.ticketing.application.ShowInfo;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/** The order and the position identify each ticket, so the id of the message is not saved. */
@Component
class OrderConfirmedListener {

    private final IssueTickets issueTickets;

    OrderConfirmedListener(IssueTickets issueTickets) {
        this.issueTickets = issueTickets;
    }

    @ApplicationModuleListener
    void on(OrderConfirmed message) {
        var show = new ShowInfo(message.showId(), message.showTitle(), message.venue(), message.startsAt());
        var tickets = message.tickets().stream()
                .map(OrderConfirmedListener::newTicket)
                .toList();
        issueTickets.issue(
                new ConfirmedOrder(message.orderId(), message.buyerId(), show, message.sectionName(), tickets),
                message.headers().correlationId());
    }

    private static NewTicket newTicket(ConfirmedTicket ticket) {
        var seat = ticket.seat();
        return new NewTicket(
                ticket.attendeeName(), seat == null ? null : new Seat(seat.seatId(), seat.row(), seat.number()));
    }
}
