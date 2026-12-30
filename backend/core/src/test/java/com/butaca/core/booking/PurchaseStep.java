package com.butaca.core.booking;

import static com.butaca.core.programs.ButacaModule.BOOKING;
import static com.butaca.core.programs.ButacaModule.PAYMENTS;
import static com.butaca.core.programs.ButacaModule.TICKETING;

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
import com.butaca.core.programs.ButacaModule;
import java.util.Locale;

/**
 * Every message of a purchase, with a purchase that sends it. Together they go through all the states
 * that are not final, before and after the module that is asked does its part.
 */
enum PurchaseStep {
    AUTHORIZE(PAYMENTS, AuthorizePayment.class, "tok_ok", "AUTHORIZING", "COMPLETED"),
    AUTHORIZED(BOOKING, PaymentAuthorized.class, "tok_ok", "AUTHORIZING", "COMPLETED"),
    DECLINED(BOOKING, PaymentDeclined.class, "tok_authorize_decline", "AUTHORIZING", "CANCELLED PAYMENT_DECLINED"),
    UNAVAILABLE(
            BOOKING,
            PaymentUnavailable.class,
            "tok_authorize_lose_request",
            "AUTHORIZING",
            "CANCELLED PAYMENT_UNAVAILABLE"),
    CAPTURE(PAYMENTS, CapturePayment.class, "tok_ok", "CAPTURING", "COMPLETED"),
    CAPTURED(BOOKING, PaymentCaptured.class, "tok_ok", "CAPTURING", "COMPLETED"),
    CAPTURE_FAILED(BOOKING, PaymentCaptureFailed.class, "tok_capture_decline", "CAPTURING", "CANCELLED CAPTURE_FAILED"),
    CONFIRM(TICKETING, OrderConfirmed.class, "tok_ok", "ISSUING", "COMPLETED"),
    ISSUED(BOOKING, TicketsIssued.class, "tok_ok", "ISSUING", "COMPLETED"),
    ISSUE_FAILED(BOOKING, TicketIssueFailed.class, "tok_ok", "ISSUING", "REFUNDED TICKETS_NOT_ISSUED"),
    VOID(PAYMENTS, VoidPayment.class, "tok_capture_decline", "VOIDING CAPTURE_FAILED", "CANCELLED CAPTURE_FAILED"),
    VOIDED(BOOKING, PaymentVoided.class, "tok_capture_decline", "VOIDING CAPTURE_FAILED", "CANCELLED CAPTURE_FAILED"),
    REFUND(PAYMENTS, RefundPayment.class, "tok_ok", "REFUNDING TICKETS_NOT_ISSUED", "REFUNDED TICKETS_NOT_ISSUED"),
    REFUNDED(BOOKING, PaymentRefunded.class, "tok_ok", "REFUNDING TICKETS_NOT_ISSUED", "REFUNDED TICKETS_NOT_ISSUED");

    private final ButacaModule handler;
    private final Class<?> message;
    private final String token;
    private final String statusBefore;
    private final String end;

    PurchaseStep(ButacaModule handler, Class<?> message, String token, String statusBefore, String end) {
        this.handler = handler;
        this.message = message;
        this.token = token;
        this.statusBefore = statusBefore;
        this.end = end;
    }

    /** The module that handles the message. */
    ButacaModule handler() {
        return handler;
    }

    /** The module whose registry has the message. The contracts of each module are in its own package. */
    ButacaModule publisher() {
        String contracts = message.getPackageName();
        return ButacaModule.valueOf(
                contracts.substring(contracts.lastIndexOf('.') + 1).toUpperCase(Locale.ROOT));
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
