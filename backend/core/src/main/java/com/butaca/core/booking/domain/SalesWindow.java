package com.butaca.core.booking.domain;

import java.time.Instant;

/** A show is sold from the opening of the sale until it starts. */
public record SalesWindow(Instant salesOpenAt, Instant startsAt) {

    public enum State {
        NOT_OPEN_YET,
        OPEN,
        CLOSED
    }

    public State stateAt(Instant now) {
        if (!now.isBefore(startsAt)) {
            return State.CLOSED;
        }
        return now.isBefore(salesOpenAt) ? State.NOT_OPEN_YET : State.OPEN;
    }
}
