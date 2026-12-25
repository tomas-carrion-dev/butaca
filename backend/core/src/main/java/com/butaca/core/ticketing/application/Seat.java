package com.butaca.core.ticketing.application;

import com.butaca.shared.SeatId;

/** A numbered place, with the text that a person needs to find it. */
public record Seat(SeatId id, String row, int number) {}
