package com.butaca.core.booking.domain;

import static java.util.stream.Collectors.toSet;

import com.butaca.core.booking.domain.RequestedPlaces.Quantity;
import com.butaca.core.booking.domain.RequestedPlaces.Seats;
import com.butaca.shared.Money;
import com.butaca.shared.SectionId;
import com.butaca.shared.ShowId;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;

/**
 * A temporary reservation in one section.
 *
 * @param seats sorted by row and number, also when the hold has ended. Empty in general admission
 * @param unitPrice the price when the places were held. Later changes do not affect it
 * @param status the saved one. {@link #statusAt} says the real one
 */
public record SeatHold(
        HoldId id,
        ShowId showId,
        SectionId sectionId,
        List<Seat> seats,
        int quantity,
        Money unitPrice,
        HoldStatus status,
        Instant expiresAt) {

    private static final Comparator<Seat> BY_ROW_AND_NUMBER =
            Comparator.comparing(Seat::row).thenComparing(Seat::number);

    public SeatHold {
        if (!seats.isEmpty() && seats.size() != quantity) {
            throw new IllegalArgumentException("A hold of " + quantity + " places with seats: " + seats.size());
        }
        seats = seats.stream().sorted(BY_ROW_AND_NUMBER).toList();
    }

    /** A hold expires at its time, even if the job that returns its places has not run yet. */
    public HoldStatus statusAt(Instant now) {
        boolean timeIsOver = !now.isBefore(expiresAt);
        return status == HoldStatus.ACTIVE && timeIsOver ? HoldStatus.EXPIRED : status;
    }

    public Money totalPrice() {
        return unitPrice.times(quantity);
    }

    /** Whether a repeated request asks for the same as the one that created this hold. */
    public boolean isFor(ShowId show, SectionId section, RequestedPlaces places) {
        return showId.equals(show) && sectionId.equals(section) && places.equals(places());
    }

    private RequestedPlaces places() {
        return seats.isEmpty()
                ? new Quantity(quantity)
                : new Seats(seats.stream().map(Seat::id).collect(toSet()));
    }

    public SeatHold withSeats(List<Seat> held) {
        return new SeatHold(id, showId, sectionId, held, quantity, unitPrice, status, expiresAt);
    }
}
