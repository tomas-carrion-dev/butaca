package com.butaca.core.ticketing.application;

import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Issues all the tickets of an order or none. Repeating an issued order does nothing. Repeating one
 * that failed only publishes the same answer again: the other order keeps the seat, and Booking
 * ignores what it already knows.
 */
@Service
public class IssueTickets {

    private final Tickets tickets;
    private final IssueResults results;

    IssueTickets(Tickets tickets, IssueResults results) {
        this.tickets = tickets;
        this.results = results;
    }

    /** The result goes in the same transaction as the tickets, so both are saved or none is. */
    @Transactional
    public void issue(ConfirmedOrder order, UUID correlationId) {
        int requested = order.tickets().size();
        int issued = tickets.issue(order);
        if (issued == requested) {
            results.issued(order.id(), correlationId);
            return;
        }
        boolean repeated = issued == 0 && tickets.countOf(order.id()) == requested;
        if (!repeated) {
            // Another order has one of the seats. It is an answer and not an error, so this is committed
            tickets.deleteAllOf(order.id());
            results.failed(order.id(), correlationId);
        }
    }
}
