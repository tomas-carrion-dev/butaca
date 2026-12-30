package com.butaca.core.invariants;

import com.butaca.core.booking.application.Inventory.ShowInventory;
import com.butaca.shared.OrderId;
import com.butaca.shared.ShowId;
import java.util.HashSet;
import java.util.Set;

/**
 * A show to check. The tests share the database, so each one names its own and never checks all.
 *
 * @param highestLimit the highest {@code maxTicketsPerBuyer} that it had. The database only keeps the last
 * @param inventedOrders the ones that the test gave tickets to, and that Booking never had
 */
public record CheckedShow(ShowId id, int highestLimit, Set<OrderId> inventedOrders) {

    public CheckedShow {
        inventedOrders = Set.copyOf(inventedOrders);
    }

    public CheckedShow(ShowId id, int highestLimit) {
        this(id, highestLimit, Set.of());
    }

    /** Its limit never went up. */
    public static CheckedShow of(ShowInventory show) {
        return new CheckedShow(show.id(), show.salesPolicy().maxTicketsPerBuyer());
    }

    /** Booking does not know it, so it has no limit. */
    public static CheckedShow withoutBooking(ShowId id) {
        return new CheckedShow(id, 0);
    }

    /** Any other ticket without an order is still wrong. */
    public CheckedShow withInventedOrder(OrderId order) {
        var all = new HashSet<>(inventedOrders);
        all.add(order);
        return new CheckedShow(id, highestLimit, all);
    }
}
