package com.butaca.core.booking.infrastructure.http;

/** @param remaining tickets that the buyer can still get. Held and sold ones no longer count */
record AllowanceDetails(int maxTicketsPerBuyer, int remaining) {}
