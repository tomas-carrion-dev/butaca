package com.butaca.core.booking.domain;

import com.butaca.core.booking.domain.RequestedPlaces.Quantity;
import com.butaca.shared.Money;
import com.butaca.shared.SectionId;
import com.butaca.shared.ShowId;
import java.time.Instant;

/**
 * A temporary reservation in one section.
 *
 * @param unitPrice the price when the places were held. Later changes do not affect it
 * @param status the saved one. {@link #statusAt} says the real one
 */
public record SeatHold(
        HoldId id,
        ShowId showId,
        SectionId sectionId,
        int quantity,
        Money unitPrice,
        HoldStatus status,
        Instant expiresAt) {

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
        return showId.equals(show) && sectionId.equals(section) && places.equals(new Quantity(quantity));
    }
}
