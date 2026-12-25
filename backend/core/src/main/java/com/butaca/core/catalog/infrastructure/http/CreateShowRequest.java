package com.butaca.core.catalog.infrastructure.http;

import com.butaca.core.catalog.application.NewShow;
import com.butaca.core.catalog.application.NewShow.NewGeneralAdmissionSection;
import com.butaca.core.catalog.application.NewShow.NewNumberedSection;
import com.butaca.core.catalog.application.NewShow.NewSeatRow;
import com.butaca.core.catalog.application.SalesPolicy;
import com.butaca.shared.Money;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Currency;
import java.util.List;

/**
 * A draft of a show. The currency is sent once, so two sections can never have different ones.
 *
 * <p>The seats of each row are numbered from 1.
 */
@SellableShow
record CreateShowRequest(
        @NotBlank @StorableText @Size(max = 200) String title,
        @NotBlank @StorableText @Size(max = 200) String venue,
        @NotNull @Future @StorableDate Instant startsAt,
        @NotNull Currency currency,
        @NotNull @Valid SalesPolicyRequest salesPolicy,
        @NotNull @Size(max = 20) List<@NotNull @Valid NumberedSectionRequest> numberedSections,
        @NotNull @Size(max = 20) List<@NotNull @Valid GeneralAdmissionSectionRequest> generalAdmissionSections) {

    /** With the precision of the database, so the answer has the date that it saves. */
    CreateShowRequest {
        startsAt = startsAt == null ? null : startsAt.truncatedTo(ChronoUnit.MICROS);
    }

    NewShow toNewShow() {
        return new NewShow(
                title,
                venue,
                startsAt,
                SalesPolicy.first(salesPolicy.salesOpenAt(), salesPolicy.maxTicketsPerBuyer()),
                numberedSections.stream().map(this::toNewSection).toList(),
                generalAdmissionSections.stream().map(this::toNewSection).toList());
    }

    private NewNumberedSection toNewSection(NumberedSectionRequest section) {
        var rows = section.rows().stream()
                .map(row -> new NewSeatRow(row.label(), row.seatCount()))
                .toList();
        return new NewNumberedSection(section.name(), new Money(section.priceMinorUnits(), currency), rows);
    }

    private NewGeneralAdmissionSection toNewSection(GeneralAdmissionSectionRequest section) {
        return new NewGeneralAdmissionSection(
                section.name(), new Money(section.priceMinorUnits(), currency), section.capacity());
    }

    record NumberedSectionRequest(
            @NotBlank @StorableText @Size(max = 100) String name,
            @NotNull @Positive @Max(100_000_000) Long priceMinorUnits,
            @NotNull @Size(min = 1, max = 50) @DistinctRows List<@NotNull @Valid SeatRowRequest> rows) {}

    record SeatRowRequest(
            @NotBlank @StorableText @Size(max = 10) String label,
            @NotNull @Positive @Max(100) Integer seatCount) {

        /** Two labels that look the same are the same. */
        SeatRowRequest {
            label = label == null ? null : label.strip();
        }
    }

    record GeneralAdmissionSectionRequest(
            @NotBlank @StorableText @Size(max = 100) String name,
            @NotNull @Positive @Max(100_000_000) Long priceMinorUnits,
            @NotNull @Positive @Max(100_000) Integer capacity) {}
}
