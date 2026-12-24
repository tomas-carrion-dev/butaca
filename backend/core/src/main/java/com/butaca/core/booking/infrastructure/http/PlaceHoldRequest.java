package com.butaca.core.booking.infrastructure.http;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.hibernate.validator.constraints.UniqueElements;
import org.jspecify.annotations.Nullable;

/**
 * Places to reserve in one section.
 *
 * @param quantity only in a general admission section
 * @param seatIds only in a numbered section
 */
@SeatsOrQuantity
record PlaceHoldRequest(
        @NotNull UUID showId,
        @NotNull UUID sectionId,
        @Positive @Max(100) @Nullable Integer quantity,

        @Size(min = 1, max = 100) @UniqueElements @Nullable List<@NotNull UUID> seatIds) {}
