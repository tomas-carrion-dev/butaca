package com.butaca.core.ticketing.infrastructure.http;

import com.butaca.core.ticketing.application.CheckInResult.Accepted;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * The person can enter.
 *
 * @param attendeeName personal data
 * @param seat missing in a general admission section
 */
record CheckInDetails(
        UUID ticketId,
        String attendeeName,
        String sectionName,
        @Nullable TicketSeat seat,
        Instant checkedInAt) {

    static CheckInDetails of(Accepted checkIn) {
        return new CheckInDetails(
                checkIn.ticket().value(),
                checkIn.attendeeName(),
                checkIn.sectionName(),
                TicketSeat.of(checkIn.seat()),
                checkIn.checkedInAt());
    }

    /** Leaves the name out, because personal data is never logged. */
    @Override
    public String toString() {
        return "CheckInDetails[ticketId=%s, checkedInAt=%s]".formatted(ticketId, checkedInAt);
    }
}
