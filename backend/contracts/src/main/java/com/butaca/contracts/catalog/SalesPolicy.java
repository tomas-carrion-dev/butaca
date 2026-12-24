package com.butaca.contracts.catalog;

import static java.util.Objects.requireNonNull;

import java.time.Instant;

/**
 * The selling rules of a show.
 *
 * @param version grows with every change. Messages have no guaranteed order, so a consumer ignores
 *     a version lower than the one it knows
 */
public record SalesPolicy(long version, Instant salesOpenAt, int maxTicketsPerBuyer) {

    public SalesPolicy {
        requireNonNull(salesOpenAt);
        if (version < 1) {
            throw new IllegalArgumentException("Versions start at 1: " + version);
        }
        if (maxTicketsPerBuyer < 1) {
            throw new IllegalArgumentException("A buyer must be able to buy a ticket: " + maxTicketsPerBuyer);
        }
    }
}
