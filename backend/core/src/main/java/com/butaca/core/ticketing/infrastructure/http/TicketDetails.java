package com.butaca.core.ticketing.infrastructure.http;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * @param seat missing in a general admission section
 * @param attendeeName personal data
 */
record TicketDetails(
        UUID ticketId,
        UUID orderId,
        UUID showId,
        String showTitle,
        String venue,
        Instant showStartsAt,
        String sectionName,
        @Nullable TicketSeat seat,
        String attendeeName,
        TicketStatus status) {

    /** Leaves the name out, because personal data is never logged. */
    @Override
    public String toString() {
        return "TicketDetails[ticketId=%s, orderId=%s, showId=%s, status=%s]"
                .formatted(ticketId, orderId, showId, status);
    }

    enum TicketStatus {
        VALID,
        USED
    }
}
