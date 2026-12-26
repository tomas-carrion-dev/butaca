package com.butaca.core.invariants;

import com.butaca.core.booking.application.Inventory.ShowInventory;
import com.butaca.shared.ShowId;

/**
 * A show to check. The tests share the database, so each one names its own and never checks all.
 *
 * @param highestLimit the highest {@code maxTicketsPerBuyer} that it had. The database only keeps the last
 */
public record CheckedShow(ShowId id, int highestLimit) {

    /** Its limit never went up. */
    public static CheckedShow of(ShowInventory show) {
        return new CheckedShow(show.id(), show.salesPolicy().maxTicketsPerBuyer());
    }

    /** Booking does not know it, so it has no limit. */
    public static CheckedShow withoutBooking(ShowId id) {
        return new CheckedShow(id, 0);
    }
}
