package com.butaca.core.ticketing.application;

import com.butaca.shared.BuyerId;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

/** Shows a buyer their tickets, newest first. */
@Service
public class ListTickets {

    private final Tickets tickets;

    ListTickets(Tickets tickets) {
        this.tickets = tickets;
    }

    /** @param after the last ticket of the page before. Null for the first page */
    public Page list(BuyerId buyer, @Nullable TicketId after, int limit) {
        // One more than the page, to know if there is another one
        List<Ticket> found = tickets.findOf(buyer, after, limit + 1);
        if (found.size() <= limit) {
            return new Page(found, null);
        }
        List<Ticket> page = found.subList(0, limit);
        return new Page(page, page.getLast().id());
    }

    /** @param last the last ticket of this page. Null if there are no more pages */
    public record Page(List<Ticket> tickets, @Nullable TicketId last) {

        public Page {
            tickets = List.copyOf(tickets);
        }
    }
}
