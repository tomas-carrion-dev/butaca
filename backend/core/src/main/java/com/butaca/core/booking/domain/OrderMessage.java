package com.butaca.core.booking.domain;

/** What an order can be told. Payments only reports definite outcomes, never an unknown one. */
public enum OrderMessage {
    PAYMENT_AUTHORIZED,
    PAYMENT_DECLINED,
    /** No provider processed the authorization. */
    PAYMENT_UNAVAILABLE,
    PAYMENT_CAPTURED,
    PAYMENT_CAPTURE_FAILED,
    /** Nothing was charged and nothing can be charged any more. */
    PAYMENT_VOIDED,
    PAYMENT_REFUNDED,
    TICKETS_ISSUED,
    /** The tickets can never be issued. */
    TICKET_ISSUE_FAILED,
    DEADLINE_PASSED
}
