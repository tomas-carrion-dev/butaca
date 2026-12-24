package com.butaca.core.booking.infrastructure.http;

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
