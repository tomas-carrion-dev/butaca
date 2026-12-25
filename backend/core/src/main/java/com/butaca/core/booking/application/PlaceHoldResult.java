package com.butaca.core.booking.application;

import java.time.Instant;

/** Every answer to a request to hold places. */
public sealed interface PlaceHoldResult {

    /** The places are held, now or by an earlier request with the same key. */
    record Placed(HoldReading reading) implements PlaceHoldResult {}

    /** The section does not exist or belongs to another show. */
    record UnknownSection() implements PlaceHoldResult {}

    record QuantityInNumberedSection() implements PlaceHoldResult {}

    record SeatsInGeneralAdmission() implements PlaceHoldResult {}

    /** S1-12 replaces it. */
    record SeatsNotSupported() implements PlaceHoldResult {}

    record NotOnSaleYet(Instant salesOpenAt) implements PlaceHoldResult {}

    record SalesClosed() implements PlaceHoldResult {}

    record NotEnoughStock() implements PlaceHoldResult {}

    /** The key belongs to a hold with another content. */
    record KeyReused() implements PlaceHoldResult {}

    record RequestInProgress() implements PlaceHoldResult {}
}
