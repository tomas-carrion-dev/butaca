package com.butaca.core.ticketing.infrastructure.http;

import com.butaca.core.ticketing.application.ListTickets.Page;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** @param nextCursor missing on the last page */
record TicketPage(List<TicketDetails> items, @Nullable String nextCursor) {

    static TicketPage of(Page page) {
        var last = page.last();
        return new TicketPage(
                page.tickets().stream().map(TicketDetails::of).toList(),
                last == null ? null : last.value().toString());
    }
}
