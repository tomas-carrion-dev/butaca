package com.butaca.core.ticketing.application;

import com.butaca.shared.OrderId;
import org.jspecify.annotations.Nullable;

/**
 * The right to enter a show.
 *
 * @param seat null in a general admission section
 * @param attendeeName personal data
 */
public record Ticket(
        TicketId id,
        OrderId orderId,
        ShowInfo show,
        String sectionName,
        @Nullable Seat seat,
        String attendeeName,
        TicketStatus status) {

    /** Leaves the name out, because personal data is never logged. */
    @Override
    public String toString() {
        return "Ticket[id=%s, orderId=%s, status=%s]".formatted(id.value(), orderId.value(), status);
    }
}
