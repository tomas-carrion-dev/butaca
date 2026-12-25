package com.butaca.core.ticketing.application;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** Every answer to the scan of a QR code. */
public sealed interface CheckInResult {

    /**
     * The person can enter.
     *
     * @param attendeeName personal data
     * @param seat null in a general admission section
     */
    record Accepted(
            TicketId ticket,
            String attendeeName,
            String sectionName,
            @Nullable Seat seat,
            Instant checkedInAt) implements CheckInResult {

        /** Leaves the name out, because personal data is never logged. */
        @Override
        public String toString() {
            return "Accepted[ticket=%s, checkedInAt=%s]".formatted(ticket.value(), checkedInAt);
        }
    }

    /** The code is not ours, was altered or has an old version. */
    record InvalidCredential() implements CheckInResult {}

    record AnotherShow() implements CheckInResult {}

    /** @param sameDevice this device made the first check-in, so it is probably a repeated scan */
    record AlreadyUsed(Instant firstCheckInAt, boolean sameDevice) implements CheckInResult {}
}
