package com.butaca.core.catalog.infrastructure.http;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

record SalesPolicyRequest(
        @NotNull @StorableDate Instant salesOpenAt,
        @NotNull @Positive @Max(100) Integer maxTicketsPerBuyer) {

    static final String OPENS_TOO_LATE = "must be before the show starts";

    /** With the precision of the database. Otherwise the same request would look like a change. */
    SalesPolicyRequest {
        salesOpenAt = salesOpenAt == null ? null : salesOpenAt.truncatedTo(ChronoUnit.MICROS);
    }
}
