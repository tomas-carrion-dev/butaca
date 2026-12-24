package com.butaca.contracts;

import static java.util.Objects.requireNonNull;

import com.butaca.shared.SeatId;

/** A numbered place, with the text that a person needs to find it. */
public record Seat(SeatId seatId, String row, int number) {

    public Seat {
        requireNonNull(seatId);
        requireNonNull(row);
        if (number < 1) {
            throw new IllegalArgumentException("Seats are numbered from 1: " + number);
        }
    }
}
