package com.butaca.core.booking.domain;

import static com.butaca.core.booking.domain.OrderAction.CONFIRM_ORDER;
import static com.butaca.core.booking.domain.OrderAction.MARK_PLACES_SOLD;
import static com.butaca.core.booking.domain.OrderAction.RAISE_ALERT;
import static com.butaca.core.booking.domain.OrderAction.REQUEST_CAPTURE;
import static com.butaca.core.booking.domain.OrderAction.REQUEST_REFUND;
import static com.butaca.core.booking.domain.OrderAction.REQUEST_VOID;
import static com.butaca.core.booking.domain.OrderAction.RETURN_HELD_PLACES;
import static com.butaca.core.booking.domain.OrderAction.RETURN_SOLD_PLACES;

import com.butaca.core.booking.domain.OrderTransition.Ignored;
import com.butaca.core.booking.domain.OrderTransition.Moved;
import java.util.List;

/**
 * Where an order is in its process. The diagram is in {@code docs/architecture/flows.md}.
 *
 * <p>Each state names the messages it ignores instead of using a {@code default} branch, so a new
 * message does not compile until they all decide what to do with it. Only a cancelled or a refunded
 * order ignores everything, because nothing can happen to it any more.
 */
public sealed interface OrderState {

    OrderTransition on(OrderMessage message);

    /** The places are locked and Payments was asked for the authorization. */
    record Authorizing() implements OrderState {

        @Override
        public OrderTransition on(OrderMessage message) {
            return switch (message) {
                case PAYMENT_AUTHORIZED -> moveTo(new Capturing(), REQUEST_CAPTURE);
                case PAYMENT_DECLINED -> moveTo(new Cancelled(OrderFailureReason.PAYMENT_DECLINED), RETURN_HELD_PLACES);
                case PAYMENT_UNAVAILABLE ->
                    moveTo(new Cancelled(OrderFailureReason.PAYMENT_UNAVAILABLE), RETURN_HELD_PLACES);
                case DEADLINE_PASSED -> moveTo(new Voiding(OrderFailureReason.DEADLINE_PASSED), REQUEST_VOID);
                case PAYMENT_CAPTURED,
                        PAYMENT_CAPTURE_FAILED,
                        PAYMENT_VOIDED,
                        PAYMENT_REFUNDED,
                        TICKETS_ISSUED,
                        TICKET_ISSUE_FAILED -> new Ignored();
            };
        }
    }

    /**
     * The capture was requested, so the buyer may already have paid. That is why the deadline changes
     * nothing from here: the order goes on until Payments says what happened.
     */
    record Capturing() implements OrderState {

        @Override
        public OrderTransition on(OrderMessage message) {
            return switch (message) {
                case PAYMENT_CAPTURED -> moveTo(new Issuing(), MARK_PLACES_SOLD, CONFIRM_ORDER);
                case PAYMENT_CAPTURE_FAILED -> moveTo(new Voiding(OrderFailureReason.CAPTURE_FAILED), REQUEST_VOID);
                case PAYMENT_AUTHORIZED,
                        PAYMENT_DECLINED,
                        PAYMENT_UNAVAILABLE,
                        PAYMENT_VOIDED,
                        PAYMENT_REFUNDED,
                        TICKETS_ISSUED,
                        TICKET_ISSUE_FAILED,
                        DEADLINE_PASSED -> new Ignored();
            };
        }
    }

    /** The buyer paid and the places are sold. Only the tickets are missing. */
    record Issuing() implements OrderState {

        @Override
        public OrderTransition on(OrderMessage message) {
            return switch (message) {
                case TICKETS_ISSUED -> moveTo(new Completed());
                case TICKET_ISSUE_FAILED ->
                    moveTo(new Refunding(OrderFailureReason.TICKETS_NOT_ISSUED), REQUEST_REFUND, RAISE_ALERT);
                case PAYMENT_AUTHORIZED,
                        PAYMENT_DECLINED,
                        PAYMENT_UNAVAILABLE,
                        PAYMENT_CAPTURED,
                        PAYMENT_CAPTURE_FAILED,
                        PAYMENT_VOIDED,
                        PAYMENT_REFUNDED,
                        DEADLINE_PASSED -> new Ignored();
            };
        }
    }

    /** The buyer has the tickets. Nothing changes it yet, but cancelling the show will. */
    record Completed() implements OrderState {

        @Override
        public OrderTransition on(OrderMessage message) {
            return switch (message) {
                case PAYMENT_AUTHORIZED,
                        PAYMENT_DECLINED,
                        PAYMENT_UNAVAILABLE,
                        PAYMENT_CAPTURED,
                        PAYMENT_CAPTURE_FAILED,
                        PAYMENT_VOIDED,
                        PAYMENT_REFUNDED,
                        TICKETS_ISSUED,
                        TICKET_ISSUE_FAILED,
                        DEADLINE_PASSED -> new Ignored();
            };
        }
    }

    /**
     * Waits until nothing can be charged, and keeps the places until then.
     *
     * <p>Payments always answers a void, also when the authorization failed. That is why a late answer
     * to the authorization changes nothing here.
     */
    record Voiding(OrderFailureReason reason) implements OrderState {

        @Override
        public OrderTransition on(OrderMessage message) {
            return switch (message) {
                case PAYMENT_VOIDED -> moveTo(new Cancelled(reason), RETURN_HELD_PLACES);
                case PAYMENT_AUTHORIZED,
                        PAYMENT_DECLINED,
                        PAYMENT_UNAVAILABLE,
                        PAYMENT_CAPTURED,
                        PAYMENT_CAPTURE_FAILED,
                        PAYMENT_REFUNDED,
                        TICKETS_ISSUED,
                        TICKET_ISSUE_FAILED,
                        DEADLINE_PASSED -> new Ignored();
            };
        }
    }

    /** It ended without a charge. */
    record Cancelled(OrderFailureReason reason) implements OrderState {

        @Override
        public OrderTransition on(OrderMessage message) {
            return new Ignored();
        }
    }

    /** The buyer paid and gets the money back. The places stay sold until then. */
    record Refunding(OrderFailureReason reason) implements OrderState {

        @Override
        public OrderTransition on(OrderMessage message) {
            return switch (message) {
                case PAYMENT_REFUNDED -> moveTo(new Refunded(reason), RETURN_SOLD_PLACES);
                case PAYMENT_AUTHORIZED,
                        PAYMENT_DECLINED,
                        PAYMENT_UNAVAILABLE,
                        PAYMENT_CAPTURED,
                        PAYMENT_CAPTURE_FAILED,
                        PAYMENT_VOIDED,
                        TICKETS_ISSUED,
                        TICKET_ISSUE_FAILED,
                        DEADLINE_PASSED -> new Ignored();
            };
        }
    }

    /** It ended with the money back. */
    record Refunded(OrderFailureReason reason) implements OrderState {

        @Override
        public OrderTransition on(OrderMessage message) {
            return new Ignored();
        }
    }

    private static OrderTransition moveTo(OrderState state, OrderAction... actions) {
        return new Moved(state, List.of(actions));
    }
}
