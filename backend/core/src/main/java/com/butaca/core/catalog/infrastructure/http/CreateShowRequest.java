package com.butaca.core.catalog.infrastructure.http;

import jakarta.validation.GroupSequence;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Currency;
import java.util.List;

/**
 * A draft of a show. The currency is sent once, so two sections can never have different ones.
 *
 * <p>The seats of each row are numbered from 1.
 */
@GroupSequence({CreateShowRequest.class, CreateShowRequest.WholeShow.class})
@SellableShow(groups = CreateShowRequest.WholeShow.class)
record CreateShowRequest(
        @NotBlank @Size(max = 200) String title,
        @NotBlank @Size(max = 200) String venue,
        @NotNull Instant startsAt,
        @NotNull Currency currency,
        @NotNull @Valid SalesPolicyRequest salesPolicy,
        @NotNull @Size(max = 20) List<@NotNull @Valid NumberedSectionRequest> numberedSections,
        @NotNull @Size(max = 20) List<@NotNull @Valid GeneralAdmissionSectionRequest> generalAdmissionSections) {

    /** Checked only when every field is valid on its own. */
    interface WholeShow {}

    record NumberedSectionRequest(
            @NotBlank @Size(max = 100) String name,
            @NotNull @Positive @Max(100_000_000) Long priceMinorUnits,
            @NotNull @Size(min = 1, max = 50) List<@NotNull @Valid SeatRowRequest> rows) {}

    record SeatRowRequest(
            @NotBlank @Size(max = 10) String label,
            @NotNull @Positive @Max(100) Integer seatCount) {}

    record GeneralAdmissionSectionRequest(
            @NotBlank @Size(max = 100) String name,
            @NotNull @Positive @Max(100_000_000) Long priceMinorUnits,
            @NotNull @Positive @Max(100_000) Integer capacity) {}
}
