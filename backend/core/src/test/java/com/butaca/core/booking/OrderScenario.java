package com.butaca.core.booking;

import static com.butaca.core.programs.ButacaModule.BOOKING;
import static com.butaca.core.programs.ButacaModule.TICKETING;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.butaca.contracts.MessageHeaders;
import com.butaca.contracts.payments.PaymentAuthorized;
import com.butaca.contracts.payments.PaymentCaptureFailed;
import com.butaca.contracts.payments.PaymentCaptured;
import com.butaca.contracts.payments.PaymentDeclined;
import com.butaca.contracts.payments.PaymentRefunded;
import com.butaca.contracts.payments.PaymentUnavailable;
import com.butaca.contracts.payments.PaymentVoided;
import com.butaca.contracts.ticketing.TicketIssueFailed;
import com.butaca.contracts.ticketing.TicketsIssued;
import com.butaca.core.booking.application.Inventory.ShowInventory;
import com.butaca.core.booking.application.OrderReading;
import com.butaca.core.booking.application.PlaceHold;
import com.butaca.core.booking.application.StartOrder;
import com.butaca.core.booking.application.StartOrderResult.Started;
import com.butaca.core.booking.domain.HoldId;
import com.butaca.core.booking.domain.OrderMessage;
import com.butaca.core.invariants.CheckedShow;
import com.butaca.core.invariants.Invariants;
import com.butaca.core.programs.MessagesOnTheirWay;
import com.butaca.core.programs.ModuleDatabases;
import com.butaca.shared.OrderId;
import com.butaca.shared.SectionId;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionOperations;

/** Pays holds, answers in the place of Payments, and reads the final state from the database. */
@TestComponent
public class OrderScenario {

    public static final String TOKEN = "tok_fictional";
    private static final Duration LIMIT = Duration.ofSeconds(20);

    private final BookingScenario booking;
    private final StartOrder startOrder;
    private final ApplicationEventPublisher events;
    private final TransactionOperations transaction;
    private final ModuleDatabases databases;
    private final MessagesOnTheirWay messages;
    private final JdbcClient jdbc;

    OrderScenario(
            BookingScenario booking,
            StartOrder startOrder,
            ApplicationEventPublisher events,
            TransactionOperations transaction,
            ModuleDatabases databases,
            MessagesOnTheirWay messages) {
        this.booking = booking;
        this.startOrder = startOrder;
        this.events = events;
        this.transaction = transaction;
        this.databases = databases;
        this.messages = messages;
        this.jdbc = databases.of(BOOKING);
    }

    /** Holds the places, and returns the request that pays them. */
    public StartOrder.Request holdToPay(PlaceHold.Request request) {
        var attendees = IntStream.rangeClosed(1, request.places().quantity())
                .mapToObj(number -> "Attendee " + number)
                .toList();
        return new StartOrder.Request(request.buyer(), UUID.randomUUID(), booking.hold(request), attendees, TOKEN);
    }

    public OrderReading pay(StartOrder.Request request) {
        return ((Started) startOrder.start(request)).order();
    }

    public OrderId payFor(PlaceHold.Request request) {
        return pay(holdToPay(request)).id();
    }

    /** What Payments or Ticketing would publish, with an id of its own. */
    public static Object message(OrderMessage type, OrderId order) {
        return message(type, order, UUID.randomUUID());
    }

    public static Object message(OrderMessage type, OrderId order, UUID id) {
        var headers = new MessageHeaders(id, Instant.parse("2026-12-24T18:30:00Z"), UUID.randomUUID());
        return switch (type) {
            case PAYMENT_AUTHORIZED -> new PaymentAuthorized(headers, order);
            case PAYMENT_DECLINED -> new PaymentDeclined(headers, order);
            case PAYMENT_UNAVAILABLE -> new PaymentUnavailable(headers, order);
            case PAYMENT_CAPTURED -> new PaymentCaptured(headers, order);
            case PAYMENT_CAPTURE_FAILED -> new PaymentCaptureFailed(headers, order);
            case PAYMENT_VOIDED -> new PaymentVoided(headers, order);
            case PAYMENT_REFUNDED -> new PaymentRefunded(headers, order);
            case TICKETS_ISSUED -> new TicketsIssued(headers, order);
            case TICKET_ISSUE_FAILED -> new TicketIssueFailed(headers, order);
            case DEADLINE_PASSED -> throw new IllegalArgumentException("Nobody publishes it");
        };
    }

    public void publish(Object message) {
        transaction.executeWithoutResult(_ -> events.publishEvent(message));
    }

    /** Publishes each answer after the one before has had all its effects. */
    public void answer(OrderId order, OrderMessage... types) {
        for (OrderMessage type : types) {
            publish(message(type, order));
            awaitDelivery(order);
        }
    }

    /** Until every message of the order, and the ones that they caused, has been handled. */
    public void awaitDelivery(OrderId order) {
        await().atMost(LIMIT).untilAsserted(() -> assertThat(messages.of(order)).isEmpty());
    }

    /** The status, with the reason if there is one. */
    public String statusOf(OrderId order) {
        return jdbc.sql("SELECT concat_ws(' ', status, failure_reason) FROM booking.order_process WHERE id = ?")
                .param(order.value())
                .query(String.class)
                .single();
    }

    public int versionOf(OrderId order) {
        return jdbc.sql("SELECT version FROM booking.order_process WHERE id = ?")
                .param(order.value())
                .query(Integer.class)
                .single();
    }

    public String statusOf(HoldId hold) {
        return jdbc.sql("SELECT status FROM booking.seat_hold WHERE id = ?")
                .param(hold.value())
                .query(String.class)
                .single();
    }

    public int ordersOf(HoldId hold) {
        return jdbc.sql("SELECT count(*) FROM booking.order_process WHERE hold_id = ?")
                .param(hold.value())
                .query(Integer.class)
                .single();
    }

    /** Each one as its type, with "ignored" if it changed nothing. */
    public List<String> historyOf(OrderId order) {
        return jdbc.sql("""
                        SELECT CASE WHEN applied THEN type ELSE type || ' ignored' END
                        FROM booking.order_message WHERE order_id = ? ORDER BY received_at
                        """).param(order.value()).query(String.class).list();
    }

    public int sold(SectionId section) {
        return jdbc.sql("SELECT sold FROM booking.section WHERE id = ?")
                .param(section.value())
                .query(Integer.class)
                .single();
    }

    /** Recalculates the invariants of a show from its data, without Payments, whose answers the tests give. */
    public void assertEverythingAddsUp(ShowInventory show) {
        assertEverythingAddsUp(CheckedShow.of(show));
    }

    /** For a show whose limit went up. */
    public void assertEverythingAddsUp(CheckedShow show) {
        invariants().assertHold(show);
    }

    /** The same, and also that nothing is left halfway. */
    public void assertEverythingIsOver(ShowInventory show) {
        assertEverythingIsOver(CheckedShow.of(show));
    }

    /** For a show with tickets of an invented order. */
    public void assertEverythingIsOver(CheckedShow show) {
        invariants().assertHoldOnceSettled(show);
    }

    private Invariants invariants() {
        return new Invariants(databases.only(BOOKING, TICKETING));
    }
}
