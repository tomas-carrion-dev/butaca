package com.butaca.core.booking.application;

import com.butaca.core.booking.domain.HoldStatus;
import com.butaca.core.booking.domain.SeatHold;
import java.time.Instant;

/** @param readAt the time of the database, the same clock that decides the expiry */
public record HoldReading(SeatHold hold, Instant readAt) {

    public HoldStatus status() {
        return hold.statusAt(readAt);
    }
}
