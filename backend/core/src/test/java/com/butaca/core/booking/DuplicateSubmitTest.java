package com.butaca.core.booking;

import static com.butaca.core.booking.BookingScenario.request;
import static com.butaca.core.booking.ShowBuilder.aShow;
import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.contracts.booking.AuthorizePayment;
import com.butaca.core.booking.application.StartOrder;
import com.butaca.core.booking.application.StartOrderResult;
import com.butaca.core.booking.application.StartOrderResult.HoldNotActive;
import com.butaca.core.booking.application.StartOrderResult.KeyReused;
import com.butaca.core.booking.application.StartOrderResult.RequestInProgress;
import com.butaca.core.booking.application.StartOrderResult.Started;
import com.butaca.shared.OrderId;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Invariant 2: however many times a buyer pays, there is one order and one request to Payments. */
@BookingTest
class DuplicateSubmitTest {

    private static final int REQUESTS = 20;

    @Autowired
    private StartOrder startOrder;

    @Autowired
    private BookingScenario booking;

    @Autowired
    private OrderScenario orders;

    @Autowired
    private SentMessages sent;

    @RepeatedTest(10)
    void theSameRequestInParallelCreatesOneOrder() throws Exception {
        var show = booking.create(aShow().generalAdmission(10));
        var request = orders.holdToPay(request(show, 2));

        var results = Race.run(REQUESTS, () -> startOrder.start(request));

        assertThat(results)
                .hasAtLeastOneElementOfType(Started.class)
                .allSatisfy(result -> assertThat(result).isInstanceOfAny(Started.class, RequestInProgress.class));
        var started = startedIn(results);
        assertThat(started.stream().distinct()).hasSize(1);
        assertThat(orders.ordersOf(request.hold())).isOne();
        orders.awaitDelivery(started.getFirst());
        assertThat(sent.of(started.getFirst())).singleElement().isInstanceOf(AuthorizePayment.class);
        orders.assertEverythingAddsUp(show);
    }

    @RepeatedTest(10)
    void twoKeysForOneHoldCreateOneOrder() throws Exception {
        var show = booking.create(aShow().generalAdmission(10));
        var request = orders.holdToPay(request(show, 2));

        var results = Race.run(List.<Callable<StartOrderResult>>of(
                () -> startOrder.start(request), () -> startOrder.start(withKey(UUID.randomUUID(), request))));

        assertThat(results)
                .hasOnlyElementsOfTypes(Started.class, HoldNotActive.class)
                .hasAtLeastOneElementOfType(HoldNotActive.class);
        assertThat(startedIn(results)).hasSize(1);
        assertThat(orders.ordersOf(request.hold())).isOne();
        orders.assertEverythingAddsUp(show);
    }

    /** The two requests do not wait for the same hold, so only the key tells them apart. */
    @RepeatedTest(10)
    void oneKeyForTwoHoldsCreatesOneOrder() throws Exception {
        var show = booking.create(aShow().generalAdmission(10));
        var hold = request(show, 2);
        var first = orders.holdToPay(hold);
        var second = withKey(first.idempotencyKey(), orders.holdToPay(request(hold.buyer(), show, 3)));

        var results = Race.run(
                List.<Callable<StartOrderResult>>of(() -> startOrder.start(first), () -> startOrder.start(second)));

        assertThat(results)
                .hasOnlyElementsOfTypes(Started.class, KeyReused.class)
                .hasAtLeastOneElementOfType(KeyReused.class);
        assertThat(startedIn(results)).hasSize(1);
        assertThat(List.of(orders.statusOf(first.hold()), orders.statusOf(second.hold())))
                .containsExactlyInAnyOrder("LOCKED", "ACTIVE");
        orders.assertEverythingAddsUp(show);
    }

    /** Also when only the limits between the parts change. */
    @Test
    void anyOtherContentIsNotTheSameRequest() {
        var show = booking.create(aShow().generalAdmission(10));
        var paid = orders.holdToPay(request(show, 2));
        var first = with(paid, List.of("Ann", "Bob"), "token");
        orders.pay(first);

        assertThat(startOrder.start(first)).isInstanceOf(Started.class);
        assertThat(List.of(
                        with(paid, List.of("Bob", "Ann"), "token"),
                        with(paid, List.of("An", "nBob"), "token"),
                        with(paid, List.of("Ann", "Bobt"), "oken"),
                        with(paid, List.of("Ann", "Bob"), "another")))
                .allSatisfy(other -> assertThat(startOrder.start(other)).isInstanceOf(KeyReused.class));
    }

    private static StartOrder.Request with(StartOrder.Request request, List<String> attendees, String token) {
        return new StartOrder.Request(request.buyer(), request.idempotencyKey(), request.hold(), attendees, token);
    }

    private static StartOrder.Request withKey(UUID key, StartOrder.Request request) {
        return new StartOrder.Request(
                request.buyer(), key, request.hold(), request.attendees(), request.paymentToken());
    }

    private static List<OrderId> startedIn(List<StartOrderResult> results) {
        return results.stream()
                .filter(Started.class::isInstance)
                .map(result -> ((Started) result).order().id())
                .toList();
    }
}
