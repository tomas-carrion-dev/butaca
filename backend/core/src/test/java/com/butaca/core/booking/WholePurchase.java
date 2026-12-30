package com.butaca.core.booking;

import static com.butaca.core.booking.BookingScenario.requestSeats;
import static com.butaca.core.booking.BookingScenario.seatsOf;
import static com.butaca.core.booking.ShowBuilder.aShow;
import static com.butaca.core.programs.ButacaModule.BOOKING;
import static com.butaca.core.programs.ButacaModule.PAYMENTS;
import static com.butaca.core.programs.ButacaModule.TICKETING;
import static com.butaca.core.ticketing.OrderBuilder.anOrder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.butaca.core.booking.application.Inventory.ShowInventory;
import com.butaca.core.booking.application.PlaceHold;
import com.butaca.core.booking.application.StartOrder;
import com.butaca.core.invariants.CheckedShow;
import com.butaca.core.invariants.Invariants;
import com.butaca.core.invariants.LedgerCheck;
import com.butaca.core.payments.ProviderSimulator;
import com.butaca.core.payments.application.ReconcileAttempts;
import com.butaca.core.programs.Butaca;
import com.butaca.core.programs.ModuleDatabases;
import com.butaca.core.ticketing.TicketingScenario;
import com.butaca.shared.OrderId;
import java.time.Duration;
import java.util.List;

/** Buys in an instance of Butaca, with the real modules and simulator, and checks how it ended. */
public final class WholePurchase {

    public static final List<Class<?>> TEST_BEANS =
            List.of(MessageFaults.class, BookingScenario.class, OrderScenario.class, TicketingScenario.class);

    private static final Duration LIMIT = Duration.ofSeconds(30);
    private static final int PLACES = 2;

    private final Butaca butaca;
    private final ProviderSimulator simulator;
    private final BookingScenario booking;
    private final OrderScenario orders;
    private final TicketingScenario ticketing;
    private final ModuleDatabases databases;
    private final Invariants invariants;
    private final LedgerCheck ledger;

    WholePurchase(Butaca butaca, ProviderSimulator simulator) {
        this.butaca = butaca;
        this.simulator = simulator;
        this.booking = butaca.bean(BOOKING, BookingScenario.class);
        this.orders = butaca.bean(BOOKING, OrderScenario.class);
        this.ticketing = butaca.bean(TICKETING, TicketingScenario.class);
        this.databases = butaca.databases();
        this.invariants = new Invariants(databases);
        this.ledger = new LedgerCheck(databases, simulator);
    }

    record Purchase(OrderId order, CheckedShow show, StartOrder.Request payment) {}

    /** With places of general admission. */
    Purchase buy(String token) {
        var show = newShow();
        return pay(CheckedShow.of(show), BookingScenario.request(show, PLACES), token);
    }

    /** With seats, and one of them already has a ticket of another order. */
    Purchase buyWhatCannotBeIssued() {
        var show = newShow();
        var seats = seatsOf(show.sections().getLast()).subList(0, PLACES);
        var invented = ticketing.issue(anOrder().show(show.id()).seats(seats.subList(1, PLACES)));
        return pay(CheckedShow.of(show).withInventedOrder(invented.id()), requestSeats(show, seats), "tok_ok");
    }

    /** Buys what makes the message of this step. */
    Purchase buy(PurchaseStep step) {
        var purchase = step.isRefunded() ? buyWhatCannotBeIssued() : buy(step.token());
        if (step == PurchaseStep.UNAVAILABLE) {
            endUncertainty(purchase);
        }
        return purchase;
    }

    private ShowInventory newShow() {
        return booking.create(aShow().generalAdmission(10).numbered(4).maxTicketsPerBuyer(PLACES));
    }

    private Purchase pay(CheckedShow show, PlaceHold.Request places, String token) {
        var held = orders.holdToPay(places);
        var payment = new StartOrder.Request(held.buyer(), held.idempotencyKey(), held.hold(), held.attendees(), token);
        return new Purchase(orders.pay(payment).id(), show, payment);
    }

    /** As if the provider had lost the request long ago. */
    private void endUncertainty(Purchase purchase) {
        await().atMost(LIMIT)
                .until(() -> databases
                                .of(PAYMENTS)
                                .sql("""
                                UPDATE payments.attempt
                                SET requested_at = requested_at - INTERVAL '1 minute', next_check_at = now()
                                WHERE status = 'UNKNOWN'
                                  AND payment_id = (SELECT id FROM payments.payment WHERE order_id = ?)
                                """)
                                .param(purchase.order().value())
                                .update()
                        == 1);
        butaca.bean(PAYMENTS, ReconcileAttempts.class).reconcile();
    }

    void endDeadline(Purchase purchase) {
        databases
                .of(BOOKING)
                .sql("UPDATE booking.order_process SET deadline_at = now() WHERE id = ?")
                .param(purchase.order().value())
                .update();
    }

    /** As if the order had been in its status for long. */
    void makeStuck(Purchase purchase) {
        databases
                .of(BOOKING)
                .sql("UPDATE booking.order_process SET status_since = now() - INTERVAL '1 hour' WHERE id = ?")
                .param(purchase.order().value())
                .update();
    }

    /** Until its listener has handled the message of this type. */
    void awaitNoPublication(Purchase purchase, Class<?> type) {
        await().atMost(LIMIT)
                .until(() ->
                        butaca.messagesOnTheirWay().of(purchase.order(), type).isEmpty());
    }

    String statusOf(Purchase purchase) {
        return orders.statusOf(purchase.order());
    }

    void awaitStatus(Purchase purchase, String status) {
        await().atMost(LIMIT).untilAsserted(() -> assertThat(statusOf(purchase)).isEqualTo(status));
    }

    void assertPlacesAreKept(Purchase purchase) {
        assertThat(orders.statusOf(purchase.payment().hold())).isEqualTo("LOCKED");
        assertThat(booking.tickets(purchase.payment().buyer(), purchase.show().id()))
                .isEqualTo(PLACES);
        invariants.assertHold(purchase.show());
    }

    /** Waits until the order ends and all its messages are handled, and compares every module and the ledger. */
    void assertEndsAs(Purchase purchase, String status) {
        awaitStatus(purchase, status);
        assertEnded(purchase);
    }

    /** In any final status. */
    void assertEnds(Purchase purchase) {
        await().atMost(LIMIT)
                .untilAsserted(() -> assertThat(statusOf(purchase)).matches("COMPLETED|CANCELLED \\w+|REFUNDED \\w+"));
        assertEnded(purchase);
    }

    private void assertEnded(Purchase purchase) {
        var order = purchase.order();
        await().atMost(LIMIT)
                .untilAsserted(
                        () -> assertThat(butaca.messagesOnTheirWay().of(order)).isEmpty());
        String status = statusOf(purchase);
        boolean completed = status.equals("COMPLETED");
        assertThat(simulator.ledger(order))
                .as("Ledger of an order that is " + status)
                .isIn(ledgersOf(status));
        assertThat(ticketing.ticketsOf(order)).hasSize(completed ? PLACES : 0);
        assertThat(orders.statusOf(purchase.payment().hold())).isEqualTo(completed ? "SOLD" : "RELEASED");
        assertThat(booking.tickets(purchase.payment().buyer(), purchase.show().id()))
                .isEqualTo(completed ? PLACES : 0);
        var applied = orders.historyOf(order).stream()
                .filter(message -> !message.endsWith("ignored"))
                .toList();
        assertThat(applied).doesNotHaveDuplicates().hasSize(orders.versionOf(order));
        invariants.assertHoldOnceSettled(purchase.show());
        ledger.assertOrdersMatch(purchase.show().id());
    }

    private static List<List<String>> ledgersOf(String status) {
        return switch (status) {
            case "COMPLETED" -> List.of(List.of("HOLD", "CHARGE"));
            case "REFUNDED TICKETS_NOT_ISSUED" -> List.of(List.of("HOLD", "CHARGE", "REFUND"));
            case "CANCELLED CAPTURE_FAILED" -> List.of(List.of("HOLD", "RELEASE"));
            // The provider may have reserved the funds or not
            case "CANCELLED DEADLINE_PASSED" -> List.of(List.of(), List.of("HOLD", "RELEASE"));
            default -> List.of(List.of());
        };
    }
}
