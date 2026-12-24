package com.butaca.contracts.booking;

import com.butaca.contracts.MessageHeaders;
import com.butaca.shared.BuyerId;
import com.butaca.shared.OrderId;
import com.butaca.shared.ShowId;
import java.time.Instant;
import java.util.List;

/**
 * The buyer paid, so the tickets can be issued. It carries everything that a ticket shows, because
 * Ticketing cannot ask Catalog or Booking.
 */
public record OrderConfirmed(
        MessageHeaders headers,
        OrderId orderId,
        BuyerId buyerId,
        ShowId showId,
        String showTitle,
        String venue,
        Instant startsAt,
        String sectionName,
        List<ConfirmedTicket> tickets) {

    public OrderConfirmed {
        tickets = List.copyOf(tickets);
        if (tickets.isEmpty()) {
            throw new IllegalArgumentException("An order needs tickets");
        }
    }
}
