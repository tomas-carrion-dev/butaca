package com.butaca.core.ticketing.infrastructure.http;

import com.butaca.core.ticketing.application.Seat;
import org.jspecify.annotations.Nullable;

/** The place that a person looks for in the venue. */
record TicketSeat(String row, int number) {

    static @Nullable TicketSeat of(@Nullable Seat seat) {
        return seat == null ? null : new TicketSeat(seat.row(), seat.number());
    }
}
