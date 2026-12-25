package com.butaca.core.booking.domain;

import com.butaca.shared.SeatId;

/** A numbered place in a row of a numbered section. */
public record Seat(SeatId id, String row, int number) {}
