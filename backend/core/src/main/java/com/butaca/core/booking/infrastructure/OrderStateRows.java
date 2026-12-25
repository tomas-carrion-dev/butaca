package com.butaca.core.booking.infrastructure;

import com.butaca.core.booking.domain.OrderFailureReason;
import com.butaca.core.booking.domain.OrderState;
import com.butaca.core.booking.domain.OrderState.Authorizing;
import com.butaca.core.booking.domain.OrderState.Cancelled;
import com.butaca.core.booking.domain.OrderState.Capturing;
import com.butaca.core.booking.domain.OrderState.Completed;
import com.butaca.core.booking.domain.OrderState.Issuing;
import com.butaca.core.booking.domain.OrderState.Refunded;
import com.butaca.core.booking.domain.OrderState.Refunding;
import com.butaca.core.booking.domain.OrderState.Voiding;
import java.sql.ResultSet;
import java.sql.SQLException;
import org.jspecify.annotations.Nullable;

/** The two columns of {@code booking.order_process} that save a state. */
final class OrderStateRows {

    private OrderStateRows() {}

    static String status(OrderState state) {
        return switch (state) {
            case Authorizing() -> "AUTHORIZING";
            case Capturing() -> "CAPTURING";
            case Issuing() -> "ISSUING";
            case Completed() -> "COMPLETED";
            case Voiding _ -> "VOIDING";
            case Cancelled _ -> "CANCELLED";
            case Refunding _ -> "REFUNDING";
            case Refunded _ -> "REFUNDED";
        };
    }

    static @Nullable String failureReason(OrderState state) {
        return switch (state) {
            case Authorizing(), Capturing(), Issuing(), Completed() -> null;
            case Voiding(var reason) -> reason.name();
            case Cancelled(var reason) -> reason.name();
            case Refunding(var reason) -> reason.name();
            case Refunded(var reason) -> reason.name();
        };
    }

    static OrderState state(ResultSet row) throws SQLException {
        String status = row.getString("status");
        return switch (status) {
            case "AUTHORIZING" -> new Authorizing();
            case "CAPTURING" -> new Capturing();
            case "ISSUING" -> new Issuing();
            case "COMPLETED" -> new Completed();
            case "VOIDING" -> new Voiding(reason(row));
            case "CANCELLED" -> new Cancelled(reason(row));
            case "REFUNDING" -> new Refunding(reason(row));
            case "REFUNDED" -> new Refunded(reason(row));
            default -> throw new IllegalStateException("Unknown status of an order: " + status);
        };
    }

    private static OrderFailureReason reason(ResultSet row) throws SQLException {
        return OrderFailureReason.valueOf(row.getString("failure_reason"));
    }
}
