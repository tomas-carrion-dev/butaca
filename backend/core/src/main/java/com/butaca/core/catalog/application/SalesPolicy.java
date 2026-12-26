package com.butaca.core.catalog.application;

import java.time.Instant;

/**
 * The selling rules of a show.
 *
 * @param version grows with every change, so that Booking ignores a message that arrives late
 */
public record SalesPolicy(long version, Instant salesOpenAt, int maxTicketsPerBuyer) {

    private static final long FIRST_VERSION = 1;

    public static SalesPolicy first(Instant salesOpenAt, int maxTicketsPerBuyer) {
        return new SalesPolicy(FIRST_VERSION, salesOpenAt, maxTicketsPerBuyer);
    }

    /** The same policy, with the same version, if nothing changes. */
    SalesPolicy changedTo(Instant newSalesOpenAt, int newMaxTicketsPerBuyer) {
        if (salesOpenAt.equals(newSalesOpenAt) && maxTicketsPerBuyer == newMaxTicketsPerBuyer) {
            return this;
        }
        return new SalesPolicy(version + 1, newSalesOpenAt, newMaxTicketsPerBuyer);
    }
}
