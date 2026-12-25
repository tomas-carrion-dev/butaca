package com.butaca.core.booking.domain;

import com.butaca.shared.SeatId;
import java.util.Set;

/** What a buyer asks for in one section. */
public sealed interface RequestedPlaces {

    int quantity();

    /** Any places of a general admission section. */
    record Quantity(int quantity) implements RequestedPlaces {

        public Quantity {
            if (quantity < 1) {
                throw new IllegalArgumentException("A hold needs places: " + quantity);
            }
        }
    }

    /** Specific seats of a numbered section. A set, because their order means nothing. */
    record Seats(Set<SeatId> seatIds) implements RequestedPlaces {

        public Seats {
            seatIds = Set.copyOf(seatIds);
            if (seatIds.isEmpty()) {
                throw new IllegalArgumentException("A hold needs seats");
            }
        }

        @Override
        public int quantity() {
            return seatIds.size();
        }
    }
}
