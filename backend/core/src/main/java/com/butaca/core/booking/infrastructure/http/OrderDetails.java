package com.butaca.core.booking.infrastructure.http;

import com.butaca.core.booking.application.OrderReading;
import com.butaca.core.booking.domain.OrderState;
import com.butaca.core.booking.domain.OrderState.Authorizing;
import com.butaca.core.booking.domain.OrderState.Cancelled;
import com.butaca.core.booking.domain.OrderState.Capturing;
import com.butaca.core.booking.domain.OrderState.Completed;
import com.butaca.core.booking.domain.OrderState.Issuing;
import com.butaca.core.booking.domain.OrderState.Refunded;
import com.butaca.core.booking.domain.OrderState.Refunding;
import com.butaca.core.booking.domain.OrderState.Voiding;
import com.butaca.shared.Money;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** @param failureReason why the order did not finish. Missing while nothing has failed */
record OrderDetails(
        UUID orderId,
        UUID showId,
        String showTitle,
        Instant showStartsAt,
        String sectionName,
        int quantity,
        Money totalPrice,
        OrderStatus status,
        @Nullable OrderFailureReason failureReason,
        Instant createdAt) {

    static OrderDetails of(OrderReading order) {
        var state = order.state();
        return new OrderDetails(
                order.id().value(),
                order.show().value(),
                order.showTitle(),
                order.showStartsAt(),
                order.sectionName(),
                order.quantity(),
                order.totalPrice(),
                statusOf(state),
                failureReasonOf(state),
                order.createdAt());
    }

    private static OrderStatus statusOf(OrderState state) {
        return switch (state) {
            case Authorizing() -> OrderStatus.AUTHORIZING;
            case Capturing() -> OrderStatus.CAPTURING;
            case Issuing() -> OrderStatus.ISSUING;
            case Completed() -> OrderStatus.COMPLETED;
            case Voiding _ -> OrderStatus.VOIDING;
            case Cancelled _ -> OrderStatus.CANCELLED;
            case Refunding _ -> OrderStatus.REFUNDING;
            case Refunded _ -> OrderStatus.REFUNDED;
        };
    }

    private static @Nullable OrderFailureReason failureReasonOf(OrderState state) {
        return switch (state) {
            case Authorizing(), Capturing(), Issuing(), Completed() -> null;
            case Voiding(var reason) -> failureReason(reason);
            case Cancelled(var reason) -> failureReason(reason);
            case Refunding(var reason) -> failureReason(reason);
            case Refunded(var reason) -> failureReason(reason);
        };
    }

    private static OrderFailureReason failureReason(com.butaca.core.booking.domain.OrderFailureReason reason) {
        return switch (reason) {
            case PAYMENT_DECLINED -> OrderFailureReason.PAYMENT_DECLINED;
            case PAYMENT_UNAVAILABLE -> OrderFailureReason.PAYMENT_UNAVAILABLE;
            case CAPTURE_FAILED -> OrderFailureReason.CAPTURE_FAILED;
            case DEADLINE_PASSED -> OrderFailureReason.DEADLINE_PASSED;
            case TICKETS_NOT_ISSUED -> OrderFailureReason.TICKETS_NOT_ISSUED;
        };
    }

    enum OrderStatus {
        AUTHORIZING,
        CAPTURING,
        ISSUING,
        COMPLETED,
        VOIDING,
        CANCELLED,
        REFUNDING,
        REFUNDED
    }

    enum OrderFailureReason {
        PAYMENT_DECLINED,
        PAYMENT_UNAVAILABLE,
        CAPTURE_FAILED,
        DEADLINE_PASSED,
        TICKETS_NOT_ISSUED
    }
}
