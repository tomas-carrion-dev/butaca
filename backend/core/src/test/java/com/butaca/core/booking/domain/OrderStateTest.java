package com.butaca.core.booking.domain;

import static com.butaca.core.booking.domain.OrderAction.CONFIRM_ORDER;
import static com.butaca.core.booking.domain.OrderAction.MARK_PLACES_SOLD;
import static com.butaca.core.booking.domain.OrderAction.RAISE_ALERT;
import static com.butaca.core.booking.domain.OrderAction.REQUEST_CAPTURE;
import static com.butaca.core.booking.domain.OrderAction.REQUEST_REFUND;
import static com.butaca.core.booking.domain.OrderAction.REQUEST_VOID;
import static com.butaca.core.booking.domain.OrderAction.RETURN_HELD_PLACES;
import static com.butaca.core.booking.domain.OrderAction.RETURN_SOLD_PLACES;
import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.core.booking.domain.OrderState.Authorizing;
import com.butaca.core.booking.domain.OrderState.Cancelled;
import com.butaca.core.booking.domain.OrderState.Capturing;
import com.butaca.core.booking.domain.OrderState.Completed;
import com.butaca.core.booking.domain.OrderState.Issuing;
import com.butaca.core.booking.domain.OrderState.Refunded;
import com.butaca.core.booking.domain.OrderState.Refunding;
import com.butaca.core.booking.domain.OrderState.Voiding;
import com.butaca.core.booking.domain.OrderTransition.Ignored;
import com.butaca.core.booking.domain.OrderTransition.Moved;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** Every state with every message, against the table of the process. */
class OrderStateTest {

    private record Step(OrderState state, OrderMessage message) {}

    private static final Map<Step, Moved> TABLE = table();

    private static Map<Step, Moved> table() {
        Map<Step, Moved> table = new HashMap<>();
        var authorizing = new Authorizing();
        table.put(
                new Step(authorizing, OrderMessage.PAYMENT_AUTHORIZED),
                new Moved(new Capturing(), List.of(REQUEST_CAPTURE)));
        table.put(
                new Step(authorizing, OrderMessage.PAYMENT_DECLINED),
                new Moved(new Cancelled(OrderFailureReason.PAYMENT_DECLINED), List.of(RETURN_HELD_PLACES)));
        table.put(
                new Step(authorizing, OrderMessage.PAYMENT_UNAVAILABLE),
                new Moved(new Cancelled(OrderFailureReason.PAYMENT_UNAVAILABLE), List.of(RETURN_HELD_PLACES)));
        table.put(
                new Step(authorizing, OrderMessage.DEADLINE_PASSED),
                new Moved(new Voiding(OrderFailureReason.DEADLINE_PASSED), List.of(REQUEST_VOID)));
        table.put(
                new Step(new Capturing(), OrderMessage.PAYMENT_CAPTURED),
                new Moved(new Issuing(), List.of(MARK_PLACES_SOLD, CONFIRM_ORDER)));
        table.put(
                new Step(new Capturing(), OrderMessage.PAYMENT_CAPTURE_FAILED),
                new Moved(new Voiding(OrderFailureReason.CAPTURE_FAILED), List.of(REQUEST_VOID)));
        table.put(new Step(new Issuing(), OrderMessage.TICKETS_ISSUED), new Moved(new Completed(), List.of()));
        table.put(
                new Step(new Issuing(), OrderMessage.TICKET_ISSUE_FAILED),
                new Moved(new Refunding(OrderFailureReason.TICKETS_NOT_ISSUED), List.of(REQUEST_REFUND, RAISE_ALERT)));
        for (var reason : OrderFailureReason.values()) {
            table.put(
                    new Step(new Voiding(reason), OrderMessage.PAYMENT_VOIDED),
                    new Moved(new Cancelled(reason), List.of(RETURN_HELD_PLACES)));
            table.put(
                    new Step(new Refunding(reason), OrderMessage.PAYMENT_REFUNDED),
                    new Moved(new Refunded(reason), List.of(RETURN_SOLD_PLACES)));
        }
        return table;
    }

    private static Stream<OrderState> states() {
        var withoutReason = Stream.of(new Authorizing(), new Capturing(), new Issuing(), new Completed());
        var withReason = Arrays.stream(OrderFailureReason.values())
                .flatMap(reason -> Stream.of(
                        new Voiding(reason), new Cancelled(reason), new Refunding(reason), new Refunded(reason)));
        return Stream.concat(withoutReason, withReason);
    }

    static Stream<Arguments> everyCombination() {
        return states().flatMap(
                        state -> Arrays.stream(OrderMessage.values()).map(message -> Arguments.of(state, message)));
    }

    @ParameterizedTest(name = "{0} on {1}")
    @MethodSource("everyCombination")
    void followsTheTableAndIgnoresTheRest(OrderState state, OrderMessage message) {
        OrderTransition expected = TABLE.get(new Step(state, message));

        assertThat(state.on(message)).isEqualTo(expected == null ? new Ignored() : expected);
    }

    /** Without this, a new state would be missing from the test above and nobody would notice. */
    @Test
    void theCombinationsIncludeEveryState() {
        assertThat(states().map(Object::getClass).distinct())
                .containsExactlyInAnyOrder(OrderState.class.getPermittedSubclasses());
    }
}
