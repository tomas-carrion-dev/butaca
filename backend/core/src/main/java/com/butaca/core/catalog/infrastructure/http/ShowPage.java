package com.butaca.core.catalog.infrastructure.http;

import com.butaca.shared.Money;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** @param nextCursor missing on the last page */
record ShowPage(List<ShowSummary> items, @Nullable String nextCursor) {

    record ShowSummary(
            UUID showId, String title, String venue, Instant startsAt, Instant salesOpenAt, Money lowestPrice) {}
}
