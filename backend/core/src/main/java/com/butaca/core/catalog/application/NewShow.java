package com.butaca.core.catalog.application;

import com.butaca.shared.Money;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;

/** A show that has no identifiers yet. All its prices have the same currency. */
public record NewShow(
        String title,
        String venue,
        Instant startsAt,
        SalesPolicy salesPolicy,
        List<NewNumberedSection> numberedSections,
        List<NewGeneralAdmissionSection> generalAdmissionSections) {

    public NewShow {
        numberedSections = List.copyOf(numberedSections);
        generalAdmissionSections = List.copyOf(generalAdmissionSections);
        long currencies = prices(numberedSections, generalAdmissionSections)
                .map(Money::currency)
                .distinct()
                .count();
        if (currencies != 1) {
            throw new IllegalArgumentException("A show needs sections, all in one currency: " + currencies);
        }
    }

    /** In the order of the sections: first the numbered ones. */
    public Stream<Money> prices() {
        return prices(numberedSections, generalAdmissionSections);
    }

    private static Stream<Money> prices(
            List<NewNumberedSection> numbered, List<NewGeneralAdmissionSection> generalAdmission) {
        return Stream.concat(
                numbered.stream().map(NewNumberedSection::price),
                generalAdmission.stream().map(NewGeneralAdmissionSection::price));
    }

    public record NewNumberedSection(String name, Money price, List<NewSeatRow> rows) {

        public NewNumberedSection {
            rows = List.copyOf(rows);
        }
    }

    public record NewSeatRow(String label, int seatCount) {}

    public record NewGeneralAdmissionSection(String name, Money price, int capacity) {}
}
