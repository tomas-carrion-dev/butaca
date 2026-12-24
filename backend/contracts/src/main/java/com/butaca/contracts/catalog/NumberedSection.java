package com.butaca.contracts.catalog;

import static java.util.Objects.requireNonNull;

import com.butaca.contracts.Seat;
import com.butaca.shared.Money;
import com.butaca.shared.SectionId;
import java.util.List;

/** A section where each ticket has its own seat. */
public record NumberedSection(SectionId sectionId, String name, Money price, List<Seat> seats) {

    public NumberedSection {
        requireNonNull(sectionId);
        requireNonNull(name);
        requireNonNull(price);
        seats = List.copyOf(seats);
        if (seats.isEmpty()) {
            throw new IllegalArgumentException("A numbered section needs seats");
        }
    }
}
