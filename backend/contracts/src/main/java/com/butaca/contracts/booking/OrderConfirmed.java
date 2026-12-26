package com.butaca.contracts.booking;

import static java.util.Objects.requireNonNull;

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
        requireNonNull(headers);
        requireNonNull(orderId);
        requireNonNull(buyerId);
        requireNonNull(showId);
        requireNonNull(showTitle);
        requireNonNull(venue);
        requireNonNull(startsAt);
        requireNonNull(sectionName);
        tickets = List.copyOf(tickets);
        if (tickets.isEmpty()) {
            throw new IllegalArgumentException("An order needs tickets");
        }
        long seated = tickets.stream().filter(ticket -> ticket.seat() != null).count();
        if (seated != 0 && seated != tickets.size()) {
            throw new IllegalArgumentException("An order has one section, so all its tickets have a seat or none has");
        }
    }
}
