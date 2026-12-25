package com.butaca.core.booking;

import static com.butaca.core.booking.BookingScenario.request;
import static com.butaca.core.booking.ShowBuilder.aShow;
import static org.assertj.core.api.Assertions.assertThat;

import com.butaca.contracts.booking.AuthorizePayment;
import com.butaca.contracts.booking.CapturePayment;
import com.butaca.contracts.booking.VoidPayment;
import com.butaca.core.booking.application.ApplyOrderDeadlines;
import com.butaca.core.booking.application.Inventory.ShowInventory;
import com.butaca.core.booking.domain.OrderMessage;
import com.butaca.shared.OrderId;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Invariant 2: the deadline competes with the authorization, and exactly one of them moves the order. */
@BookingTest
class DeadlineVersusAuthorizationTest {

    private static final int ROUNDS = 60;
    private static final int LONGEST_WAIT_IN_MILLISECONDS = 12;

    @Autowired
    private ApplyOrderDeadlines applyOrderDeadlines;

    @Autowired
    private BookingScenario booking;

    @Autowired
    private OrderScenario orders;

    @Autowired
    private SentMessages sent;

    @Autowired
    private JdbcClient jdbc;

    @Test
    void onlyOneOfThemWins() throws Exception {
        long seed = new Random().nextLong();
        System.out.println("DeadlineVersusAuthorizationTest seed: " + seed);
        var random = new Random(seed);
        var show = booking.create(aShow().generalAdmission(1_000));
        int deadlineWins = 0;

        for (int round = 0; round < ROUNDS; round++) {
            var order = orders.payFor(request(show, 1));
            endDeadline(order, random.nextInt(LONGEST_WAIT_IN_MILLISECONDS));
            var authorized = OrderScenario.message(OrderMessage.PAYMENT_AUTHORIZED, order);

            // Two instances look for overdue orders while the authorization arrives
            Race.run(List.<Callable<Boolean>>of(
                    () -> applyDeadlinesUntilItMoves(order), () -> applyDeadlinesUntilItMoves(order), () -> {
                        orders.publish(authorized);
                        return true;
                    }));
            orders.awaitDelivery(order);

            boolean deadlineWon = orders.statusOf(order).equals("VOIDING DEADLINE_PASSED");
            deadlineWins += deadlineWon ? 1 : 0;
            assertThat(orders.statusOf(order)).isIn("VOIDING DEADLINE_PASSED", "CAPTURING");
            assertThat(orders.versionOf(order)).isOne();
            assertThat(sent.of(order))
                    .hasSize(2)
                    .hasOnlyElementsOfTypes(
                            AuthorizePayment.class, deadlineWon ? VoidPayment.class : CapturePayment.class);
        }
        System.out.println("The deadline won " + deadlineWins + " of " + ROUNDS + " rounds");
        orders.assertEverythingAddsUp(show);
    }

    /** More than two batches. An order that is still in time stays as it is. */
    @Test
    void movesEveryOverdueOrderAndNoOther() {
        var show = booking.create(aShow().generalAdmission(100));
        var overdue = payMany(show, 25);
        var inTime = orders.payFor(request(show, 1));
        overdue.forEach(order -> endDeadline(order, 0));

        applyOrderDeadlines.apply();
        applyOrderDeadlines.apply();

        assertThat(overdue).allSatisfy(order -> {
            assertThat(orders.statusOf(order)).isEqualTo("VOIDING DEADLINE_PASSED");
            assertThat(orders.historyOf(order)).containsExactly("DEADLINE_PASSED");
            orders.awaitDelivery(order);
            assertThat(sent.of(order, VoidPayment.class)).hasSize(1);
        });
        assertThat(orders.statusOf(inTime)).isEqualTo("AUTHORIZING");
        // Nothing goes back to the stock before Payments answers the void
        assertThat(booking.held(show.sections().getFirst().id())).isEqualTo(overdue.size() + 1);
        orders.assertEverythingAddsUp(show);
    }

    private List<OrderId> payMany(ShowInventory show, int quantity) {
        List<OrderId> paid = new ArrayList<>();
        for (int index = 0; index < quantity; index++) {
            paid.add(orders.payFor(request(show, 1)));
        }
        return paid;
    }

    private void endDeadline(OrderId order, int milliseconds) {
        jdbc.sql(
                        "UPDATE booking.order_process SET deadline_at = clock_timestamp() + ? * INTERVAL '1 millisecond' WHERE id = ?")
                .params(milliseconds, order.value())
                .update();
    }

    private boolean applyDeadlinesUntilItMoves(OrderId order) {
        while (orders.statusOf(order).equals("AUTHORIZING")) {
            applyOrderDeadlines.apply();
        }
        return true;
    }
}
