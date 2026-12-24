package com.butaca.core.catalog.infrastructure.http;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Instant;

record SalesPolicyRequest(
        @NotNull Instant salesOpenAt,
        @NotNull @Positive @Max(100) Integer maxTicketsPerBuyer) {}
