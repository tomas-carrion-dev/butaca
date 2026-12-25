package com.butaca.core.booking.domain;

import static com.butaca.core.booking.domain.OrderAction.MARK_PLACES_SOLD;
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
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** What must be true for any messages, in any order and repeated any number of times. */
class OrderSequencesTest {

    private static final int ORDERS = 10_000;
    private static final int MESSAGES_PER_ORDER = 60;
    private static final Set<Class<?>> FINAL_STATES = Set.of(Completed.class, Cancelled.class, Refunded.class);
    private static final Set<OrderAction> RETURNS = Set.of(RETURN_HELD_PLACES, RETURN_SOLD_PLACES);
    private static final Set<OrderAction> PLACES = Set.of(MARK_PLACES_SOLD, RETURN_HELD_PLACES, RETURN_SOLD_PLACES);

    private static List<List<Step>> histories = List.of();

    private record Step(OrderState before, OrderMessage message, OrderTransition result) {

        OrderState after() {
            return switch (result) {
                case Moved moved -> moved.state();
                case Ignored ignored -> before;
            };
        }

        List<OrderAction> actions() {
            return switch (result) {
                case Moved moved -> moved.actions();
                case Ignored ignored -> List.of();
            };
        }
    }

    @BeforeAll
    static void sendRandomMessages() {
        long seed = new Random().nextLong();
        System.out.println("OrderSequencesTest seed: " + seed);
        var random = new Random(seed);
        histories =
                IntStream.range(0, ORDERS).mapToObj(order -> history(random)).toList();
    }

    private static List<Step> history(Random random) {
        var messages = OrderMessage.values();
        List<Step> history = new ArrayList<>();
        OrderState state = new Authorizing();
        for (int i = 0; i < MESSAGES_PER_ORDER; i++) {
            var message = messages[random.nextInt(messages.length)];
            var step = new Step(state, message, state.on(message));
            history.add(step);
            state = step.after();
        }
        return history;
    }

    /** Without this, the other tests could pass because the messages never got far. */
    @Test
    void theMessagesReachEveryState() {
        assertThat(histories.stream()
                        .flatMap(List::stream)
                        .<Class<?>>map(step -> step.after().getClass()))
                .contains(OrderState.class.getPermittedSubclasses());
    }

    /**
     * Places are returned at most once, never in an order that ended well, and always in one that ended
     * badly. Once they are sold, the order can only be completed or refunded.
     */
    @Test
    void whatHappenedToThePlacesAlwaysMatchesTheState() {
        assertThat(histories).allSatisfy(history -> {
            List<OrderAction> done = new ArrayList<>();
            for (var step : history) {
                step.actions().stream().filter(PLACES::contains).forEach(done::add);
                assertThat(done).isEqualTo(placesActionsUntil(step.after()));
            }
        });
    }

    private static List<OrderAction> placesActionsUntil(OrderState state) {
        return switch (state) {
            case Authorizing _, Capturing _, Voiding _ -> List.of();
            case Cancelled _ -> List.of(RETURN_HELD_PLACES);
            case Issuing _, Completed _, Refunding _ -> List.of(MARK_PLACES_SOLD);
            case Refunded _ -> List.of(MARK_PLACES_SOLD, RETURN_SOLD_PLACES);
        };
    }

    /** After asking for a charge or for a void, only Payments can say that the money is safe. */
    @Test
    void returnsThePlacesOnlyWhenTheOutcomeOfThePaymentIsKnown() {
        assertThat(histories).allSatisfy(history -> {
            Set<OrderAction> requested = new HashSet<>();
            for (var step : history) {
                if (step.actions().stream().anyMatch(RETURNS::contains)) {
                    assertThat(step.message()).isIn(confirmationsAfter(requested));
                }
                requested.addAll(step.actions());
            }
        });
    }

    private static Set<OrderMessage> confirmationsAfter(Set<OrderAction> requested) {
        if (requested.contains(REQUEST_REFUND)) {
            return Set.of(OrderMessage.PAYMENT_REFUNDED);
        }
        if (requested.contains(REQUEST_VOID)) {
            return Set.of(OrderMessage.PAYMENT_VOIDED);
        }
        return requested.contains(REQUEST_CAPTURE)
                ? Set.of()
                : Set.of(OrderMessage.PAYMENT_DECLINED, OrderMessage.PAYMENT_UNAVAILABLE);
    }

    @Test
    void requestsEachPaymentOperationAtMostOnce() {
        assertThat(histories)
                .allSatisfy(history -> assertThat(actions(history).stream()
                                .filter(Set.of(REQUEST_CAPTURE, REQUEST_VOID, REQUEST_REFUND)::contains))
                        .doesNotHaveDuplicates());
    }

    @Test
    void aFinalStateNeverChanges() {
        assertThat(histories.stream()
                        .flatMap(List::stream)
                        .filter(step -> FINAL_STATES.contains(step.before().getClass())))
                .isNotEmpty()
                .allSatisfy(step -> assertThat(step.result()).isEqualTo(new Ignored()));
    }

    private static List<OrderAction> actions(List<Step> history) {
        return history.stream().flatMap(step -> step.actions().stream()).toList();
    }
}
