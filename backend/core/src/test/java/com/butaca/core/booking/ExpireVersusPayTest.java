package com.butaca.core.booking;

import static com.butaca.core.booking.BookingScenario.request;
import static com.butaca.core.booking.BookingScenario.requestSeats;
import static com.butaca.core.booking.BookingScenario.seatsOf;
import static com.butaca.core.booking.ShowBuilder.aShow;
import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.core.booking.application.ExpireHolds;
import com.butaca.core.booking.application.Inventory.ShowInventory;
import com.butaca.core.booking.application.PlaceHold;
import com.butaca.core.booking.application.ReleaseHold;
import com.butaca.core.booking.application.ReleaseHold.Outcome;
import com.butaca.core.booking.application.StartOrder;
import com.butaca.core.booking.application.StartOrderResult;
import com.butaca.core.booking.application.StartOrderResult.HoldExpired;
import com.butaca.core.booking.application.StartOrderResult.HoldNotActive;
import com.butaca.core.booking.application.StartOrderResult.Started;
import com.butaca.core.booking.domain.HoldId;
import com.butaca.core.booking.domain.OrderMessage;
import com.butaca.shared.BuyerId;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Invariant 5: paying competes with the end of the hold, and exactly one of them wins. */
@BookingTest
class ExpireVersusPayTest {

    private static final int ROUNDS = 40;
    private static final int PLACES = 2;
    private static final int LONGEST_WAIT_IN_MILLISECONDS = 20;

    @Autowired
    private StartOrder startOrder;

    @Autowired
    private ExpireHolds expireHolds;

    @Autowired
    private ReleaseHold releaseHold;

    @Autowired
    private BookingScenario booking;

    @Autowired
    private OrderScenario orders;

    @Autowired
    private JdbcClient jdbc;

    @Test
    void payingAndExpiringNeverBothWin() throws Exception {
        long seed = new Random().nextLong();
        System.out.println("ExpireVersusPayTest seed: " + seed);
        var random = new Random(seed);
        var show = newShow();

        for (int round = 0; round < ROUNDS; round++) {
            var payment = orders.holdToPay(places(show, round));
            var paid = new AtomicReference<StartOrderResult>();
            endSoon(payment.hold(), random.nextInt(LONGEST_WAIT_IN_MILLISECONDS));

            Race.run(List.<Callable<Boolean>>of(
                    () -> {
                        paid.set(startOrder.start(payment));
                        return true;
                    },
                    () -> expireUntilItEnds(payment.hold()),
                    () -> expireUntilItEnds(payment.hold())));

            assertThat(paid.get()).isInstanceOfAny(Started.class, HoldExpired.class);
            assertThat(orders.statusOf(payment.hold())).isEqualTo(paid.get() instanceof Started ? "LOCKED" : "EXPIRED");
            orders.assertEverythingAddsUp(show);
        }
    }

    @Test
    void payingAndReleasingNeverBothWin() throws Exception {
        var show = newShow();

        for (int round = 0; round < ROUNDS; round++) {
            var payment = orders.holdToPay(places(show, round));
            var paid = new AtomicReference<StartOrderResult>();
            var released = new AtomicReference<Outcome>();

            Race.run(List.<Callable<Boolean>>of(
                    () -> {
                        paid.set(startOrder.start(payment));
                        return true;
                    },
                    () -> {
                        released.set(releaseHold.release(payment.hold(), payment.buyer()));
                        return true;
                    }));

            boolean payerWon = paid.get() instanceof Started;
            assertThat(paid.get()).isInstanceOfAny(Started.class, HoldNotActive.class);
            assertThat(released.get()).isEqualTo(payerWon ? Outcome.IN_AN_ORDER : Outcome.RELEASED);
            assertThat(orders.statusOf(payment.hold())).isEqualTo(payerWon ? "LOCKED" : "RELEASED");
            orders.assertEverythingAddsUp(show);
        }
    }

    /** Payments has not answered, or it still has to say that nothing can be charged any more. */
    @Test
    void nobodyReturnsThePlacesWhileThePaymentHasNoAnswer() {
        var show = newShow();

        for (int index = 0; index < 2; index++) {
            var payment = orders.holdToPay(places(show, index));
            var order = orders.pay(payment).id();
            booking.endTimeOf(payment.hold());
            assertCannotEnd(show, payment);

            orders.answer(order, OrderMessage.PAYMENT_AUTHORIZED);
            assertCannotEnd(show, payment);

            orders.answer(order, OrderMessage.PAYMENT_CAPTURE_FAILED);
            assertThat(orders.statusOf(order)).isEqualTo("VOIDING CAPTURE_FAILED");
            assertCannotEnd(show, payment);

            orders.answer(order, OrderMessage.PAYMENT_VOIDED);
            assertThat(orders.statusOf(payment.hold())).isEqualTo("RELEASED");
            orders.assertEverythingAddsUp(show);
        }
        assertThat(booking.held(show.sections().getFirst().id())).isZero();
        assertThat(booking.takenSeats(show.sections().getLast().id())).isEmpty();
    }

    private void assertCannotEnd(ShowInventory show, StartOrder.Request payment) {
        expireHolds.expire();
        assertThat(releaseHold.release(payment.hold(), payment.buyer())).isEqualTo(Outcome.IN_AN_ORDER);
        assertThat(orders.statusOf(payment.hold())).isEqualTo("LOCKED");
        assertThat(booking.tickets(payment.buyer(), show.id())).isEqualTo(PLACES);
        orders.assertEverythingAddsUp(show);
    }

    private ShowInventory newShow() {
        return booking.create(aShow().generalAdmission(1_000).numbered(ROUNDS * PLACES));
    }

    /** One round in general admission and the next one with seats. */
    private static PlaceHold.Request places(ShowInventory show, int round) {
        var seats = seatsOf(show.sections().getLast());
        return round % 2 == 0
                ? request(show, PLACES)
                : requestSeats(
                        new BuyerId(UUID.randomUUID()), show, seats.subList(round * PLACES, (round + 1) * PLACES));
    }

    private void endSoon(HoldId hold, int milliseconds) {
        jdbc.sql(
                        "UPDATE booking.seat_hold SET expires_at = clock_timestamp() + ? * INTERVAL '1 millisecond' WHERE id = ?")
                .params(milliseconds, hold.value())
                .update();
    }

    private boolean expireUntilItEnds(HoldId hold) {
        while (orders.statusOf(hold).equals("ACTIVE")) {
            expireHolds.expire();
        }
        return true;
    }
}
