package com.butaca.core.booking.domain;

import java.time.Instant;

/**
 * The selling rules of a show, which its organizer can change.
 *
 * @param version grows with every change
 */
public record SalesPolicy(long version, Instant salesOpenAt, int maxTicketsPerBuyer) {}
