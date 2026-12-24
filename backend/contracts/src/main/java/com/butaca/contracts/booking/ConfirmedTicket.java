package com.butaca.contracts.booking;

import com.butaca.contracts.Seat;
import org.jspecify.annotations.Nullable;

/**
 * One ticket to issue.
 *
 * @param attendeeName personal data
 * @param seat null in a general admission section
 */
public record ConfirmedTicket(String attendeeName, @Nullable Seat seat) {

    /** Leaves the name out, because personal data is never logged. */
    @Override
    public String toString() {
        return "ConfirmedTicket[seat=%s]".formatted(seat);
    }
}
