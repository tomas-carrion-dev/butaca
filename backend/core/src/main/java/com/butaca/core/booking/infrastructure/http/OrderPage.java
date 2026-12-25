package com.butaca.core.booking.infrastructure.http;

import com.butaca.core.booking.application.ListOrders.Page;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** @param nextCursor missing on the last page */
record OrderPage(List<OrderDetails> items, @Nullable String nextCursor) {

    static OrderPage of(Page page) {
        var last = page.last();
        return new OrderPage(
                page.orders().stream().map(OrderDetails::of).toList(),
                last == null ? null : last.value().toString());
    }
}
