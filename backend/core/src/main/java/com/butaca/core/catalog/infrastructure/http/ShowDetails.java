package com.butaca.core.catalog.infrastructure.http;

import com.butaca.shared.Money;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

record ShowDetails(
        UUID showId,
        String title,
        String venue,
        Instant startsAt,
        SalesPolicyDetails salesPolicy,
        List<SectionDetails> sections) {

    record SalesPolicyDetails(Instant salesOpenAt, int maxTicketsPerBuyer) {}

    /** @param rows empty in a general admission section */
    record SectionDetails(
            UUID sectionId, String name, SectionKind kind, Money price, int capacity, List<SeatRow> rows) {}

    enum SectionKind {
        NUMBERED,
        GENERAL_ADMISSION
    }

    record SeatRow(String label, List<ShowSeat> seats) {}

    record ShowSeat(UUID seatId, int number) {}
}
