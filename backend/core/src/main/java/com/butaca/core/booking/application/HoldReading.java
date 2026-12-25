package com.butaca.core.booking.application;

import com.butaca.core.booking.domain.HoldStatus;
import com.butaca.core.booking.domain.Seat;
import com.butaca.core.booking.domain.SeatHold;
import java.time.Instant;
import java.util.List;

/** @param readAt the time of the database, the same clock that decides the expiry */
public record HoldReading(SeatHold hold, Instant readAt) {

    public HoldReading withSeats(List<Seat> seats) {
        return new HoldReading(hold.withSeats(seats), readAt);
    }

    public HoldStatus status() {
        return hold.statusAt(readAt);
    }
}
