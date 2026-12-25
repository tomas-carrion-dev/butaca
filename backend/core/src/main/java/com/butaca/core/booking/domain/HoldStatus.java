package com.butaca.core.booking.domain;

public enum HoldStatus {
    ACTIVE,
    /** Its order is in progress, and decides what happens to it. */
    LOCKED,
    SOLD,
    EXPIRED,
    RELEASED
}
