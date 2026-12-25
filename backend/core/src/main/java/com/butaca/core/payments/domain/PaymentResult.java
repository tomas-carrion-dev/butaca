package com.butaca.core.payments.domain;

/** What Payments tells Booking. */
public enum PaymentResult {
    AUTHORIZED,
    DECLINED,
    UNAVAILABLE,
    CAPTURED,
    CAPTURE_FAILED,
    VOIDED,
    REFUNDED
}
