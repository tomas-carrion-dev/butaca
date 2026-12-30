package com.butaca.core.booking;

import static com.butaca.core.booking.BookingScenario.request;
import static com.butaca.core.booking.OrderScenario.message;
import static com.butaca.core.booking.ShowBuilder.aShow;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.butaca.contracts.booking.AuthorizePayment;
import com.butaca.contracts.booking.CapturePayment;
import com.butaca.contracts.booking.OrderConfirmed;
import com.butaca.contracts.booking.RefundPayment;
import com.butaca.contracts.booking.VoidPayment;
import com.butaca.contracts.ticketing.TicketsIssued;
import com.butaca.core.booking.application.ApplyOrderMessage;
import com.butaca.core.booking.application.Orders.ReceivedMessage;
import com.butaca.core.booking.domain.OrderMessage;
import com.butaca.core.ticketing.TicketingScenario;
import com.butaca.shared.OrderId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Messages arrive repeated, late and at once. Each one counts once, and an order moves once at a time. */
@BookingTest
@ExtendWith(OutputCaptureExtension.class)
class OrderMessagesOnceTest {

    private static final int THREADS = 8;
    private static final int COPIES = 6;
    private static final int ORDERS = 60;

    @Autowired
    private ApplyOrderMessage applyOrderMessage;

    @Autowired
    private BookingScenario booking;

    @Autowired
    private OrderScenario orders;

    @Autowired
    private TicketingScenario ticketing;

    @Autowired
    private SentMessages sent;

    @Autowired
    private JdbcClient jdbc;

    static List<Arguments> steps() {
        return List.of(
                step("AUTHORIZING", OrderMessage.PAYMENT_AUTHORIZED, "CAPTURING", CapturePayment.class),
                step("AUTHORIZING", OrderMessage.PAYMENT_DECLINED, "CANCELLED PAYMENT_DECLINED", null),
                step("AUTHORIZING", OrderMessage.PAYMENT_UNAVAILABLE, "CANCELLED PAYMENT_UNAVAILABLE", null),
                step("CAPTURING", OrderMessage.PAYMENT_CAPTURED, "COMPLETED", OrderConfirmed.class),
                step("CAPTURING", OrderMessage.PAYMENT_CAPTURE_FAILED, "VOIDING CAPTURE_FAILED", VoidPayment.class),
                step("VOIDING", OrderMessage.PAYMENT_VOIDED, "CANCELLED CAPTURE_FAILED", null),
                step("ISSUING", OrderMessage.TICKETS_ISSUED, "COMPLETED", null),
                step("ISSUING", OrderMessage.TICKET_ISSUE_FAILED, "REFUNDING TICKETS_NOT_ISSUED", RefundPayment.class),
                step("REFUNDING", OrderMessage.PAYMENT_REFUNDED, "REFUNDED TICKETS_NOT_ISSUED", null));
    }

    private static Arguments step(String from, OrderMessage message, String to, Class<?> output) {
        return Arguments.of(from, message, to, output);
    }

    /**
     * Half of the copies are the same message at once, as with two instances, and half have an id of their own. Then
     * the same one is sent again. Not at once: Modulith takes equal messages that leave together for the same one.
     */
    @ParameterizedTest
    @MethodSource("steps")
    void aRepeatedMessageMovesTheOrderOnce(String from, OrderMessage type, String to, Class<?> output)
            throws Exception {
        var show = booking.create(aShow().generalAdmission(100));
        var payment = orders.holdToPay(request(show, 2));
        var order = orders.pay(payment).id();
        take(order, payment.hold().value(), from);
        if (type == OrderMessage.TICKETS_ISSUED) {
            ticketing.saveTickets(order, show.id(), 2);
        }
        int sentBefore = sent.of(order).size();
        int version = orders.versionOf(order);
        var id = UUID.randomUUID();
        var repeated = new ReceivedMessage(id, order, type, UUID.randomUUID());
        List<Callable<Boolean>> copies = new ArrayList<>();
        for (int copy = 0; copy < COPIES; copy++) {
            boolean same = copy % 2 == 0;
            copies.add(() -> {
                if (same) {
                    applyOrderMessage.apply(repeated);
                } else {
                    orders.publish(message(type, order));
                }
                return true;
            });
        }

        Race.run(copies);
        orders.awaitDelivery(order);
        for (int delivery = 0; delivery < 2; delivery++) {
            orders.publish(message(type, order, id));
            orders.awaitDelivery(order);
        }

        assertThat(orders.statusOf(order)).isEqualTo(to);
        var history = orders.historyOf(order).stream()
                .filter(entry -> entry.startsWith(type.name()))
                .toList();
        assertThat(history)
                .hasSize(1 + COPIES / 2)
                .containsOnlyOnce(type.name())
                .contains(type + " ignored");
        assertThat(sent.of(order)).hasSize(sentBefore + (output == null ? 0 : 1));
        if (output != null) {
            assertThat(sent.of(order, output)).hasSize(1);
        }
        // Completing after the capture is another change, with the answer of Ticketing
        assertThat(orders.versionOf(order)).isEqualTo(version + (type == OrderMessage.PAYMENT_CAPTURED ? 2 : 1));
        orders.assertEverythingAddsUp(show);
    }

    /** Without the messages in between, because the real Ticketing would answer them. */
    private void take(OrderId order, UUID hold, String status) {
        orders.awaitDelivery(order);
        boolean paid = List.of("ISSUING", "REFUNDING").contains(status);
        String reason = Map.of("VOIDING", "CAPTURE_FAILED", "REFUNDING", "TICKETS_NOT_ISSUED")
                .get(status);
        jdbc.sql("UPDATE booking.order_process SET status = ?, failure_reason = ? WHERE id = ?")
                .params(status, reason, order.value())
                .update();
        if (paid) {
            jdbc.sql("UPDATE booking.seat_hold SET status = 'SOLD' WHERE id = ?")
                    .param(hold)
                    .update();
            jdbc.sql("""
                            UPDATE booking.section SET held = 0, sold = 2
                            WHERE id = (SELECT section_id FROM booking.seat_hold WHERE id = ?)
                            """).param(hold).update();
        }
    }

    /** Several answers to the same request, which Payments never gives. Even so, only one counts. */
    @Test
    void crossedMessagesNeverMoveAnOrderTwiceFromTheSameState() throws Exception {
        long seed = new Random().nextLong();
        System.out.println("OrderMessagesOnceTest seed: " + seed);
        var show = booking.create(aShow().generalAdmission(1_000));
        Map<OrderId, List<ReceivedMessage>> received = new HashMap<>();
        for (int index = 0; index < ORDERS; index++) {
            var order = orders.payFor(request(show, 1));
            received.put(
                    order,
                    List.of(
                            received(OrderMessage.PAYMENT_AUTHORIZED, order),
                            received(OrderMessage.PAYMENT_AUTHORIZED, order),
                            received(OrderMessage.PAYMENT_DECLINED, order),
                            received(OrderMessage.PAYMENT_CAPTURE_FAILED, order)));
        }
        var messages =
                new ArrayList<>(received.values().stream().flatMap(List::stream).toList());
        Collections.shuffle(messages, new Random(seed));
        // Neighbours are of the same order, so that the threads meet
        messages.sort(
                (one, other) -> one.order().value().compareTo(other.order().value()));

        Race.run(shareOut(messages));

        for (OrderId order : received.keySet()) {
            orders.awaitDelivery(order);
            long applied = orders.historyOf(order).stream()
                    .filter(entry -> !entry.endsWith("ignored"))
                    .count();
            assertThat(orders.historyOf(order)).hasSize(4);
            assertThat(orders.versionOf(order)).isEqualTo((int) applied);
            assertThat(sent.of(order, AuthorizePayment.class)).hasSize(1);
            assertThat(sent.of(order)).hasSize(sentIn(orders.statusOf(order)));
        }
        orders.assertEverythingAddsUp(show);
    }

    /** One message for each thread in turn. Any error fails the race. */
    private List<Callable<Boolean>> shareOut(List<ReceivedMessage> messages) {
        List<Callable<Boolean>> threads = new ArrayList<>();
        for (int thread = 0; thread < THREADS; thread++) {
            int first = thread;
            threads.add(() -> {
                for (int next = first; next < messages.size(); next += THREADS) {
                    applyOrderMessage.apply(messages.get(next));
                }
                return true;
            });
        }
        return threads;
    }

    private static int sentIn(String status) {
        return switch (status) {
            case "CANCELLED PAYMENT_DECLINED" -> 1;
            case "CAPTURING" -> 2;
            case "VOIDING CAPTURE_FAILED" -> 3;
            default -> throw new AssertionError("Impossible status: " + status);
        };
    }

    private static ReceivedMessage received(OrderMessage type, OrderId order) {
        return new ReceivedMessage(UUID.randomUUID(), order, type, UUID.randomUUID());
    }

    /** With an exception, the message would be delivered again for ever. */
    @Test
    void aMessageOfAnUnknownOrderIsReportedAndForgotten(CapturedOutput output) {
        var order = new OrderId(UUID.randomUUID());

        var message = (TicketsIssued) message(OrderMessage.TICKETS_ISSUED, order);
        orders.publish(message);
        orders.awaitDelivery(order);

        assertThat(output.getAll()
                        .lines()
                        .filter(line -> line.contains(order.value().toString())))
                .singleElement()
                .asString()
                .contains(
                        "ERROR",
                        "TICKETS_ISSUED",
                        message.headers().correlationId().toString());
        assertThat(orders.historyOf(order)).isEmpty();
    }

    /** A bug elsewhere must not leave an order that moved without its places. */
    @Test
    void nothingIsSavedIfThePlacesAreNotTheOnesOfTheOrder() {
        var show = booking.create(aShow().generalAdmission(10));
        var payment = orders.holdToPay(request(show, 2));
        var order = orders.pay(payment).id();
        jdbc.sql("UPDATE booking.seat_hold SET status = 'RELEASED' WHERE id = ?")
                .param(payment.hold().value())
                .update();

        assertThatThrownBy(() -> applyOrderMessage.apply(received(OrderMessage.PAYMENT_DECLINED, order)))
                // Spring wraps it, because it comes from a repository
                .hasRootCauseInstanceOf(IllegalStateException.class)
                .hasMessageContaining("is not LOCKED");

        assertThat(orders.statusOf(order)).isEqualTo("AUTHORIZING");
        assertThat(orders.historyOf(order)).isEmpty();
    }
}
