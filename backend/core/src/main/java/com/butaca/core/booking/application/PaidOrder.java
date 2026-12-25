package com.butaca.core.booking.application;

import com.butaca.core.booking.domain.Seat;
import java.time.Instant;
import java.util.List;

/**
 * What the tickets of an order show.
 *
 * @param attendees personal data, in the order of the seats
 * @param seats empty in general admission
 */
public record PaidOrder(
        String showTitle,
        String venue,
        Instant startsAt,
        String sectionName,
        List<String> attendees,
        List<Seat> seats) {

    public PaidOrder {
        attendees = List.copyOf(attendees);
        seats = List.copyOf(seats);
        if (!seats.isEmpty() && seats.size() != attendees.size()) {
            throw new IllegalArgumentException(
                    "An order of " + seats.size() + " seats with attendees: " + attendees.size());
        }
    }

    public PaidOrder withSeats(List<Seat> sold) {
        return new PaidOrder(showTitle, venue, startsAt, sectionName, attendees, sold);
    }

    /** Leaves the names out, because personal data is never logged. */
    @Override
    public String toString() {
        return "PaidOrder[showTitle=%s, sectionName=%s, seats=%s]".formatted(showTitle, sectionName, seats);
    }
}
