package com.butaca.core.booking;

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
import com.butaca.shared.OrderId;
import com.butaca.shared.SectionId;
import com.butaca.shared.ShowId;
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
    private final JdbcClient jdbc;

    OrderScenario(
            BookingScenario booking,
            StartOrder startOrder,
            ApplicationEventPublisher events,
            TransactionOperations transaction,
            JdbcClient jdbc) {
        this.booking = booking;
        this.startOrder = startOrder;
        this.events = events;
        this.transaction = transaction;
        this.jdbc = jdbc;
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
        var headers = new MessageHeaders(UUID.randomUUID(), Instant.parse("2026-12-24T18:30:00Z"), UUID.randomUUID());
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
        await().atMost(LIMIT)
                .untilAsserted(() -> assertThat(publicationsOf(order)).isEmpty());
    }

    public List<String> publicationsOf(OrderId order) {
        return jdbc.sql("SELECT serialized_event FROM events.event_publication WHERE strpos(serialized_event, ?) > 0")
                .param(order.value().toString())
                .query(String.class)
                .list();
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

    /** Recalculates the inventory and the allowances of a show from its holds. */
    public void assertEverythingAddsUp(ShowInventory show) {
        assertThat(wrongCounters(show.id())).as("Sections with wrong counters").isEmpty();
        assertThat(wrongSeats(show.id())).as("Seats with a wrong hold").isEmpty();
        assertThat(wrongAllowances(show.id()))
                .as("Buyers with a wrong allowance")
                .isEmpty();
    }

    /** Only general admission has counters. */
    private List<String> wrongCounters(ShowId show) {
        return jdbc.sql("""
                        SELECT concat(s.name, ': held ', s.held, ', sold ', s.sold, ', but the holds say ',
                                      h.held, ' and ', h.sold)
                        FROM booking.section s
                        CROSS JOIN LATERAL (
                          SELECT coalesce(sum(quantity) FILTER (WHERE status IN ('ACTIVE', 'LOCKED')), 0) AS held,
                                 coalesce(sum(quantity) FILTER (WHERE status = 'SOLD'), 0) AS sold
                          FROM booking.seat_hold WHERE section_id = s.id AND NOT s.numbered
                        ) h
                        WHERE s.show_id = ? AND (s.held <> h.held OR s.sold <> h.sold)
                        """).param(show.value()).query(String.class).list();
    }

    private List<String> wrongSeats(ShowId show) {
        return jdbc.sql("""
                        SELECT concat(s.id, ' has ', s.hold_id, ' and should have ', h.id)
                        FROM booking.seat s
                        JOIN booking.section c ON c.id = s.section_id
                        LEFT JOIN (booking.held_seat a JOIN booking.seat_hold h
                                   ON h.id = a.hold_id AND h.status IN ('ACTIVE', 'LOCKED', 'SOLD'))
                          ON a.seat_id = s.id
                        WHERE c.show_id = ? AND s.hold_id IS DISTINCT FROM h.id
                        """).param(show.value()).query(String.class).list();
    }

    private List<String> wrongAllowances(ShowId show) {
        return jdbc.sql("""
                        SELECT concat(a.buyer_id, ' has ', a.tickets, ' and should have ', h.tickets)
                        FROM booking.buyer_allowance a
                        CROSS JOIN LATERAL (
                          SELECT coalesce(sum(quantity), 0) AS tickets
                          FROM booking.seat_hold h JOIN booking.section s ON s.id = h.section_id
                          WHERE s.show_id = a.show_id AND h.buyer_id = a.buyer_id
                            AND h.status IN ('ACTIVE', 'LOCKED', 'SOLD')
                        ) h
                        WHERE a.show_id = ? AND a.tickets <> h.tickets
                        """).param(show.value()).query(String.class).list();
    }
}
