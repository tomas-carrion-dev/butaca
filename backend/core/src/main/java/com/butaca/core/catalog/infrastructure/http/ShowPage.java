package com.butaca.core.catalog.infrastructure.http;

import com.butaca.core.catalog.application.FindShows.Page;
import com.butaca.shared.Money;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** @param nextCursor missing on the last page */
record ShowPage(List<ShowSummary> items, @Nullable String nextCursor) {

    static ShowPage of(Page page) {
        var last = page.last();
        return new ShowPage(
                page.shows().stream().map(ShowSummary::of).toList(), last == null ? null : ShowCursor.write(last));
    }

    record ShowSummary(
            UUID showId, String title, String venue, Instant startsAt, Instant salesOpenAt, Money lowestPrice) {

        private static ShowSummary of(com.butaca.core.catalog.application.ShowSummary show) {
            return new ShowSummary(
                    show.id().value(),
                    show.title(),
                    show.venue(),
                    show.startsAt(),
                    show.salesOpenAt(),
                    show.lowestPrice());
        }
    }
}
