package com.butaca.core.payments.domain;

import com.butaca.core.payments.domain.NextStep.Finish;
import com.butaca.core.payments.domain.NextStep.Impossible;
import com.butaca.core.payments.domain.NextStep.Repeated;
import com.butaca.core.payments.domain.NextStep.Request;
import com.butaca.core.payments.domain.NextStep.Wait;

/** Where the payment of an order is, and what it can do from there. */
public enum PaymentStatus {
    AUTHORIZING,
    /** Booking asked for the void while the authorization was unresolved. */
    VOID_REQUESTED,
    AUTHORIZED,
    DECLINED,
    UNAVAILABLE,
    CAPTURING,
    CAPTURED,
    /** The charge failed, but the funds are still reserved. */
    CAPTURE_FAILED,
    VOIDING,
    VOIDED,
    REFUNDING,
    REFUNDED;

    /** For the first capture of the payment: a repeated one is known by its attempt. */
    public NextStep capture() {
        return this == AUTHORIZED ? new Request(CAPTURING, Operation.CAPTURE) : new Impossible();
    }

    /** For the first refund of the payment: a repeated one is known by its attempt. */
    public NextStep refund() {
        return this == CAPTURED ? new Request(REFUNDING, Operation.REFUND) : new Impossible();
    }

    /** Booking keeps the seats until the payment is voided, so every void that is possible ends as such. */
    public NextStep voidPayment() {
        return switch (this) {
            case AUTHORIZING -> new Wait(VOID_REQUESTED);
            case AUTHORIZED, CAPTURE_FAILED -> new Request(VOIDING, Operation.VOID);
            case DECLINED, UNAVAILABLE -> new Finish(VOIDED, PaymentResult.VOIDED);
            case VOID_REQUESTED, VOIDING, VOIDED -> new Repeated();
            case CAPTURING, CAPTURED, REFUNDING, REFUNDED -> new Impossible();
        };
    }

    /** The provider answered what this payment was waiting for. */
    public NextStep after(Outcome outcome) {
        return switch (this) {
            case AUTHORIZING ->
                switch (outcome) {
                    case APPROVED -> new Finish(AUTHORIZED, PaymentResult.AUTHORIZED);
                    case DECLINED -> new Finish(DECLINED, PaymentResult.DECLINED);
                    case NOT_PROCESSED -> new Finish(UNAVAILABLE, PaymentResult.UNAVAILABLE);
                };
            case VOID_REQUESTED ->
                outcome == Outcome.APPROVED
                        ? new Request(VOIDING, Operation.VOID)
                        : new Finish(VOIDED, PaymentResult.VOIDED);
            case CAPTURING ->
                switch (outcome) {
                    case APPROVED -> new Finish(CAPTURED, PaymentResult.CAPTURED);
                    case DECLINED -> new Finish(CAPTURE_FAILED, PaymentResult.CAPTURE_FAILED);
                    case NOT_PROCESSED -> throw impossible(outcome);
                };
            case VOIDING -> onlyIfApproved(outcome, new Finish(VOIDED, PaymentResult.VOIDED));
            case REFUNDING -> onlyIfApproved(outcome, new Finish(REFUNDED, PaymentResult.REFUNDED));
            case AUTHORIZED, DECLINED, UNAVAILABLE, CAPTURED, CAPTURE_FAILED, VOIDED, REFUNDED ->
                throw impossible(outcome);
        };
    }

    /** Otherwise the attempt stays unresolved, and nobody says that the money went back. */
    private NextStep onlyIfApproved(Outcome outcome, Finish finish) {
        if (outcome != Outcome.APPROVED) {
            throw impossible(outcome);
        }
        return finish;
    }

    private IllegalStateException impossible(Outcome outcome) {
        return new IllegalStateException("A payment in " + this + " cannot end an attempt as " + outcome);
    }
}
