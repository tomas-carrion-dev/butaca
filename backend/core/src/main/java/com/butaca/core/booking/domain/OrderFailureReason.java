package com.butaca.core.booking.domain;

/** Why an order did not finish. */
public enum OrderFailureReason {
    PAYMENT_DECLINED,
    PAYMENT_UNAVAILABLE,
    CAPTURE_FAILED,
    DEADLINE_PASSED,
    TICKETS_NOT_ISSUED
}
