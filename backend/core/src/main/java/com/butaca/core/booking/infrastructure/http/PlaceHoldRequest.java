package com.butaca.core.booking.infrastructure.http;

import static java.util.stream.Collectors.toSet;

import com.butaca.core.booking.domain.RequestedPlaces;
import com.butaca.core.booking.domain.RequestedPlaces.Quantity;
import com.butaca.core.booking.domain.RequestedPlaces.Seats;
import com.butaca.shared.SeatId;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Objects;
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

        @Size(min = 1, max = 100) @UniqueElements @Nullable List<@NotNull UUID> seatIds) {

    /** Only for a valid request, which has exactly one of the two. */
    RequestedPlaces places() {
        return seatIds == null
                ? new Quantity(Objects.requireNonNull(quantity))
                : new Seats(seatIds.stream().map(SeatId::new).collect(toSet()));
    }
}
