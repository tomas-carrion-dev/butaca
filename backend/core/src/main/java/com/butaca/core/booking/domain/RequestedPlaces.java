package com.butaca.core.booking.domain;

import com.butaca.shared.SeatId;
import java.util.List;

/** What a buyer asks for in one section. */
public sealed interface RequestedPlaces {

    /** Any places of a general admission section. */
    record Quantity(int quantity) implements RequestedPlaces {

        public Quantity {
            if (quantity < 1) {
                throw new IllegalArgumentException("A hold needs places: " + quantity);
            }
        }
    }

    /** Specific seats of a numbered section. */
    record Seats(List<SeatId> seatIds) implements RequestedPlaces {

        public Seats {
            seatIds = List.copyOf(seatIds);
        }
    }
}
