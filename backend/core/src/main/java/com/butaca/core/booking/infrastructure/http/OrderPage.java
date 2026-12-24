package com.butaca.core.booking.infrastructure.http;

import java.util.List;
import org.jspecify.annotations.Nullable;

/** @param nextCursor missing on the last page */
record OrderPage(List<OrderDetails> items, @Nullable String nextCursor) {}
