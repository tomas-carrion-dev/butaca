package com.butaca.core.ticketing.infrastructure.http;

import java.util.List;
import org.jspecify.annotations.Nullable;

/** @param nextCursor missing on the last page */
record TicketPage(List<TicketDetails> items, @Nullable String nextCursor) {}
