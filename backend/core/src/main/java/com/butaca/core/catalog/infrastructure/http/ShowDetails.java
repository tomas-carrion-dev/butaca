package com.butaca.core.catalog.infrastructure.http;

import com.butaca.core.catalog.application.Section;
import com.butaca.core.catalog.application.Section.GeneralAdmissionSection;
import com.butaca.core.catalog.application.Section.NumberedSection;
import com.butaca.core.catalog.application.Show;
import com.butaca.shared.Money;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

record ShowDetails(
        UUID showId,
        String title,
        String venue,
        Instant startsAt,
        SalesPolicyDetails salesPolicy,
        List<SectionDetails> sections) {

    static ShowDetails of(Show show) {
        var policy = show.salesPolicy();
        return new ShowDetails(
                show.id().value(),
                show.title(),
                show.venue(),
                show.startsAt(),
                new SalesPolicyDetails(policy.salesOpenAt(), policy.maxTicketsPerBuyer()),
                show.sections().stream().map(SectionDetails::of).toList());
    }

    record SalesPolicyDetails(Instant salesOpenAt, int maxTicketsPerBuyer) {}

    /** @param rows empty in a general admission section */
    record SectionDetails(
            UUID sectionId, String name, SectionKind kind, Money price, int capacity, List<SeatRow> rows) {

        private static SectionDetails of(Section section) {
            return switch (section) {
                case NumberedSection numbered ->
                    of(
                            numbered,
                            SectionKind.NUMBERED,
                            numbered.rows().stream().map(SeatRow::of).toList());
                case GeneralAdmissionSection generalAdmission ->
                    of(generalAdmission, SectionKind.GENERAL_ADMISSION, List.of());
            };
        }

        private static SectionDetails of(Section section, SectionKind kind, List<SeatRow> rows) {
            return new SectionDetails(
                    section.id().value(), section.name(), kind, section.price(), section.capacity(), rows);
        }
    }

    enum SectionKind {
        NUMBERED,
        GENERAL_ADMISSION
    }

    record SeatRow(String label, List<ShowSeat> seats) {

        private static SeatRow of(Section.SeatRow row) {
            return new SeatRow(
                    row.label(),
                    IntStream.range(0, row.seats().size())
                            .mapToObj(
                                    index -> new ShowSeat(row.seats().get(index).value(), index + 1))
                            .toList());
        }
    }

    record ShowSeat(UUID seatId, int number) {}
}
