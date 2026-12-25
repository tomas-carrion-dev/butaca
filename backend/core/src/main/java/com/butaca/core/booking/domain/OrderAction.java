package com.butaca.core.booking.domain;

/** What must be done when an order changes its state. */
public enum OrderAction {
    REQUEST_CAPTURE,
    REQUEST_VOID,
    REQUEST_REFUND,
    MARK_PLACES_SOLD,
    /** Ask Ticketing for the tickets. */
    CONFIRM_ORDER,
    RETURN_HELD_PLACES,
    RETURN_SOLD_PLACES,
    /** Tell a person that something needs attention. */
    RAISE_ALERT
}
