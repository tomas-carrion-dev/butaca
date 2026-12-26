package com.butaca.core.catalog.application;

import com.butaca.shared.Money;
import com.butaca.shared.SeatId;
import com.butaca.shared.SectionId;
import java.util.List;

/** A part of the venue with one price. */
public sealed interface Section {

    SectionId id();

    String name();

    Money price();

    int capacity();

    /** Each ticket has its own seat. */
    record NumberedSection(SectionId id, String name, Money price, List<SeatRow> rows) implements Section {

        public NumberedSection {
            rows = List.copyOf(rows);
        }

        @Override
        public int capacity() {
            return rows.stream().mapToInt(row -> row.seats().size()).sum();
        }
    }

    record GeneralAdmissionSection(SectionId id, String name, Money price, int capacity) implements Section {}

    /** @param seats in order: the number of each seat is its place, from 1 */
    record SeatRow(String label, List<SeatId> seats) {

        public SeatRow {
            seats = List.copyOf(seats);
        }
    }
}
