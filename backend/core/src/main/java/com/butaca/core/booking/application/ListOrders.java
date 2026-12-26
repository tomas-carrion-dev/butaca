package com.butaca.core.booking.application;

import com.butaca.shared.BuyerId;
import com.butaca.shared.OrderId;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

/** Shows a buyer their orders, newest first. */
@Service
public class ListOrders {

    private final Orders orders;

    ListOrders(Orders orders) {
        this.orders = orders;
    }

    /** @param after the last order of the page before. Null for the first page */
    public Page list(BuyerId buyer, @Nullable OrderId after, int limit) {
        // One more than the page, to know if there is another one
        List<OrderReading> found = orders.findOf(buyer, after, limit + 1);
        if (found.size() <= limit) {
            return new Page(found, null);
        }
        List<OrderReading> page = found.subList(0, limit);
        return new Page(page, page.getLast().id());
    }

    /** @param last the last order of this page. Null if there are no more pages */
    public record Page(List<OrderReading> orders, @Nullable OrderId last) {

        public Page {
            orders = List.copyOf(orders);
        }
    }
}
