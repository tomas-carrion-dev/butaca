package com.butaca.core.payments;

import static com.butaca.core.programs.ButacaModule.PAYMENTS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.butaca.contracts.MessageHeaders;
import com.butaca.contracts.booking.AuthorizePayment;
import com.butaca.contracts.booking.CapturePayment;
import com.butaca.contracts.booking.RefundPayment;
import com.butaca.contracts.booking.VoidPayment;
import com.butaca.core.invariants.CheckedShow;
import com.butaca.core.invariants.Invariants;
import com.butaca.core.invariants.LedgerCheck;
import com.butaca.core.payments.application.ReconcileAttempts;
import com.butaca.core.payments.domain.Operation;
import com.butaca.core.payments.domain.PaymentResult;
import com.butaca.core.programs.MessagesOnTheirWay;
import com.butaca.core.programs.ModuleDatabases;
import com.butaca.shared.Money;
import com.butaca.shared.OrderId;
import com.butaca.shared.ShowId;
import java.time.Duration;
import java.time.Instant;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/** Sends commands as Booking does, moves the time of the attempts and reads how everything ended. */
@TestComponent
class PaymentsScenario {

    static final String APPROVED = "tok_ok";

    private static final Duration LIMIT = Duration.ofSeconds(20);
    private static final Money AMOUNT = new Money(4500, Currency.getInstance("EUR"));

    private final ApplicationEventPublisher events;
    private final TransactionTemplate transaction;
    private final ModuleDatabases databases;
    private final MessagesOnTheirWay messages;
    private final JdbcClient jdbc;
    private final ReconcileAttempts reconcileAttempts;
    private final ReceivedResults results;
    private final ProviderSimulator simulator;

    PaymentsScenario(
            ApplicationEventPublisher events,
            TransactionTemplate transaction,
            ModuleDatabases databases,
            MessagesOnTheirWay messages,
            ReconcileAttempts reconcileAttempts,
            ReceivedResults results,
            ProviderSimulator simulator) {
        this.events = events;
        this.transaction = transaction;
        this.databases = databases;
        this.messages = messages;
        this.jdbc = databases.of(PAYMENTS);
        this.reconcileAttempts = reconcileAttempts;
        this.results = results;
        this.simulator = simulator;
    }

    static OrderId newOrder() {
        return new OrderId(UUID.randomUUID());
    }

    /** Every message of an order has the same correlation id, and this is it. */
    static UUID correlationOf(OrderId order) {
        return new UUID(order.value().getLeastSignificantBits(), order.value().getMostSignificantBits());
    }

    static AuthorizePayment authorization(OrderId order, String token) {
        return new AuthorizePayment(headers(order), order, showOf(order), AMOUNT, token);
    }

    private static MessageHeaders headers(OrderId order) {
        return new MessageHeaders(UUID.randomUUID(), Instant.parse("2026-12-25T18:30:00Z"), correlationOf(order));
    }

    private static ShowId showOf(OrderId order) {
        return new ShowId(order.value());
    }

    void authorize(OrderId order, String token) {
        send(authorization(order, token));
    }

    void send(OrderId order, Operation operation) {
        send(command(order, operation));
    }

    /** With an id of its own. */
    static Object command(OrderId order, Operation operation) {
        return switch (operation) {
            case AUTHORIZE -> authorization(order, APPROVED);
            case CAPTURE -> new CapturePayment(headers(order), order, showOf(order));
            case VOID -> new VoidPayment(headers(order), order, showOf(order));
            case REFUND -> new RefundPayment(headers(order), order, showOf(order));
        };
    }

    void send(Object command) {
        transaction.executeWithoutResult(_ -> events.publishEvent(command));
    }

    /** A new order with this token, after everything that comes before the operation went well. */
    OrderId readyFor(Operation operation, String token) {
        var order = newOrder();
        if (operation != Operation.AUTHORIZE) {
            authorize(order, token);
            awaitResults(order, PaymentResult.AUTHORIZED);
        }
        if (operation == Operation.REFUND) {
            send(order, Operation.CAPTURE);
            awaitResults(order, PaymentResult.AUTHORIZED, PaymentResult.CAPTURED);
        }
        return order;
    }

    /** Sends the operation that {@link #readyFor} left ready. */
    void start(OrderId order, Operation operation, String token) {
        if (operation == Operation.AUTHORIZE) {
            authorize(order, token);
        } else {
            send(order, operation);
        }
    }

    /** These and no more: it also waits until no message is on its way. */
    void awaitResults(OrderId order, PaymentResult... expected) {
        await().atMost(LIMIT).untilAsserted(() -> assertThat(results(order)).containsExactly(expected));
        awaitNoMessageOf(order);
        assertThat(results(order)).containsExactly(expected);
    }

    void awaitNoMessageOf(OrderId order) {
        await().atMost(LIMIT).untilAsserted(() -> assertThat(messages.of(order)).isEmpty());
    }

    /** Invariant 2, from our data and from the ledger. These orders are not in Booking. */
    void assertChargedOnce(OrderId order) {
        new Invariants(databases.only(PAYMENTS)).assertHold(CheckedShow.withoutBooking(showOf(order)));
        new LedgerCheck(databases, simulator).assertChargedOnce(showOf(order));
    }

    List<PaymentResult> results(OrderId order) {
        return results.of(order).stream().map(ReceivedResults.Received::result).toList();
    }

    void awaitAttempt(OrderId order, Operation operation, String status) {
        await().atMost(LIMIT)
                .untilAsserted(() -> assertThat(attempt(order, operation)).containsExactly(status));
    }

    /** Its status, or empty if there is no attempt. */
    List<String> attempt(OrderId order, Operation operation) {
        return jdbc.sql("""
                        SELECT a.status
                        FROM payments.attempt a
                        JOIN payments.payment p ON p.id = a.payment_id
                        WHERE p.order_id = ? AND a.operation = ?
                        """)
                .params(order.value(), operation.name())
                .query(String.class)
                .list();
    }

    UUID keyOf(OrderId order, Operation operation) {
        return jdbc.sql("""
                        SELECT a.id
                        FROM payments.attempt a
                        JOIN payments.payment p ON p.id = a.payment_id
                        WHERE p.order_id = ? AND a.operation = ?
                        """)
                .params(order.value(), operation.name())
                .query(UUID.class)
                .single();
    }

    List<String> status(OrderId order) {
        return jdbc.sql("SELECT status FROM payments.payment WHERE order_id = ?")
                .param(order.value())
                .query(String.class)
                .list();
    }

    /** As if its attempts had been saved this long before. */
    void age(OrderId order, Duration time) {
        jdbc.sql("""
                        UPDATE payments.attempt
                        SET requested_at = requested_at - ? * INTERVAL '1 millisecond'
                        WHERE payment_id = (SELECT id FROM payments.payment WHERE order_id = ?)
                        """).params(time.toMillis(), order.value()).update();
    }

    /** Only the unresolved attempt: several at once would lock the attempts of a payment in a different order. */
    void makeDue(OrderId order) {
        jdbc.sql("""
                        UPDATE payments.attempt
                        SET next_check_at = now()
                        WHERE payment_id = (SELECT id FROM payments.payment WHERE order_id = ?)
                          AND status IN ('REQUESTED', 'UNKNOWN')
                        """).param(order.value()).update();
    }

    /** Without waiting for the pause between checks, and only for this order. */
    void reconcile(OrderId order) {
        postponeTheOthers(order);
        makeDue(order);
        reconcileAttempts.reconcile();
    }

    /** The tests share the database, and some leave an attempt unresolved on purpose. */
    private void postponeTheOthers(OrderId order) {
        jdbc.sql("""
                        UPDATE payments.attempt a
                        SET next_check_at = now() + INTERVAL '1 hour'
                        FROM payments.payment p
                        WHERE p.id = a.payment_id AND p.order_id <> ?
                          AND a.status IN ('REQUESTED', 'UNKNOWN') AND a.next_check_at < now() + INTERVAL '30 minutes'
                        """).param(order.value()).update();
    }
}
