package com.butaca.core.booking;

import com.butaca.contracts.booking.AuthorizePayment;
import com.butaca.contracts.booking.CapturePayment;
import com.butaca.contracts.booking.OrderConfirmed;
import com.butaca.contracts.booking.RefundPayment;
import com.butaca.contracts.booking.VoidPayment;
import com.butaca.contracts.payments.PaymentAuthorized;
import com.butaca.contracts.payments.PaymentCaptureFailed;
import com.butaca.contracts.payments.PaymentCaptured;
import com.butaca.contracts.payments.PaymentDeclined;
import com.butaca.contracts.payments.PaymentRefunded;
import com.butaca.contracts.payments.PaymentUnavailable;
import com.butaca.contracts.payments.PaymentVoided;
import com.butaca.contracts.ticketing.TicketIssueFailed;
import com.butaca.contracts.ticketing.TicketsIssued;

/**
 * Every message of a purchase, with a purchase that sends it. Together they go through all the states
 * that are not final, before and after the module that is asked does its part.
 */
enum PurchaseStep {
    AUTHORIZE(AuthorizePayment.class, "tok_ok", "AUTHORIZING", "COMPLETED"),
    AUTHORIZED(PaymentAuthorized.class, "tok_ok", "AUTHORIZING", "COMPLETED"),
    DECLINED(PaymentDeclined.class, "tok_authorize_decline", "AUTHORIZING", "CANCELLED PAYMENT_DECLINED"),
    UNAVAILABLE(PaymentUnavailable.class, "tok_authorize_lose_request", "AUTHORIZING", "CANCELLED PAYMENT_UNAVAILABLE"),
    CAPTURE(CapturePayment.class, "tok_ok", "CAPTURING", "COMPLETED"),
    CAPTURED(PaymentCaptured.class, "tok_ok", "CAPTURING", "COMPLETED"),
    CAPTURE_FAILED(PaymentCaptureFailed.class, "tok_capture_decline", "CAPTURING", "CANCELLED CAPTURE_FAILED"),
    CONFIRM(OrderConfirmed.class, "tok_ok", "ISSUING", "COMPLETED"),
    ISSUED(TicketsIssued.class, "tok_ok", "ISSUING", "COMPLETED"),
    ISSUE_FAILED(TicketIssueFailed.class, "tok_ok", "ISSUING", "REFUNDED TICKETS_NOT_ISSUED"),
    VOID(VoidPayment.class, "tok_capture_decline", "VOIDING CAPTURE_FAILED", "CANCELLED CAPTURE_FAILED"),
    VOIDED(PaymentVoided.class, "tok_capture_decline", "VOIDING CAPTURE_FAILED", "CANCELLED CAPTURE_FAILED"),
    REFUND(RefundPayment.class, "tok_ok", "REFUNDING TICKETS_NOT_ISSUED", "REFUNDED TICKETS_NOT_ISSUED"),
    REFUNDED(PaymentRefunded.class, "tok_ok", "REFUNDING TICKETS_NOT_ISSUED", "REFUNDED TICKETS_NOT_ISSUED");

    private final Class<?> message;
    private final String token;
    private final String statusBefore;
    private final String end;

    PurchaseStep(Class<?> message, String token, String statusBefore, String end) {
        this.message = message;
        this.token = token;
        this.statusBefore = statusBefore;
        this.end = end;
    }

    Class<?> message() {
        return message;
    }

    String token() {
        return token;
    }

    /** Of the order, until this message is handled. */
    String statusBefore() {
        return statusBefore;
    }

    /** The status of the order when everything is over. */
    String end() {
        return end;
    }

    /** One of its seats already has a ticket, so it can never have its own. */
    boolean isRefunded() {
        return end.startsWith("REFUNDED");
    }
}
