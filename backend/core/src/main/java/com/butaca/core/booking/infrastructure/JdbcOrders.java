package com.butaca.core.booking.infrastructure;

import com.butaca.core.booking.application.OrderInProcess;
import com.butaca.core.booking.application.OrderReading;
import com.butaca.core.booking.application.Orders;
import com.butaca.core.booking.application.Orders.Insertion.Inserted;
import com.butaca.core.booking.application.Orders.Insertion.KeyInProgress;
import com.butaca.core.booking.application.Orders.Insertion.KeyTaken;
import com.butaca.core.booking.application.PaidOrder;
import com.butaca.core.booking.domain.HoldId;
import com.butaca.core.booking.domain.OrderState;
import com.butaca.shared.BuyerId;
import com.butaca.shared.Money;
import com.butaca.shared.OrderId;
import com.butaca.shared.ShowId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Currency;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.MDC;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.SqlArrayValue;
import org.springframework.stereotype.Repository;

@Repository
class JdbcOrders implements Orders {

    private static final String ORDER_COLUMNS = """
            SELECT o.id, s.show_id, w.title, w.starts_at, s.name AS section_name, h.quantity,
                   h.unit_price_minor_units, h.currency, o.status, o.failure_reason, o.created_at
            """;

    private static final String FROM_ORDER = """
            FROM booking.order_process o
            JOIN booking.seat_hold h ON h.id = o.hold_id
            JOIN booking.section s ON s.id = h.section_id
            JOIN booking.show w ON w.id = s.show_id
            """;

    private final JdbcClient jdbc;

    private record InsertedRow(OrderId id, UUID correlationId) {}

    JdbcOrders(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<EarlierOrder> findByKey(BuyerId buyer, UUID idempotencyKey) {
        return jdbc.sql(ORDER_COLUMNS + ", o.request_hash\n" + FROM_ORDER
                        + "WHERE o.buyer_id = :buyer AND o.idempotency_key = :key")
                .param("buyer", buyer.value())
                .param("key", idempotencyKey)
                .query((row, number) -> new EarlierOrder(orderReading(row, number), row.getString("request_hash")))
                .optional();
    }

    @Override
    public Optional<OrderReading> find(OrderId id, BuyerId buyer) {
        return jdbc.sql(ORDER_COLUMNS + FROM_ORDER + "WHERE o.id = :id AND o.buyer_id = :buyer")
                .param("id", id.value())
                .param("buyer", buyer.value())
                .query(JdbcOrders::orderReading)
                .optional();
    }

    @Override
    public List<OrderReading> findOf(BuyerId buyer, @Nullable OrderId after, int limit) {
        var query = jdbc.sql(ORDER_COLUMNS + FROM_ORDER + """
                        WHERE o.buyer_id = :buyer %s
                        ORDER BY o.id DESC
                        LIMIT :limit
                        """.formatted(after == null ? "" : "AND o.id < :after"))
                .param("buyer", buyer.value())
                .param("limit", limit);
        return (after == null ? query : query.param("after", after.value()))
                .query(JdbcOrders::orderReading)
                .list();
    }

    /** With the same key in another open transaction, PostgreSQL waits here until that one ends. */
    @Override
    public Insertion insert(NewOrder order) {
        try {
            return insertUnlessTheKeyExists(order)
                    .map(inserted -> withAttendees(inserted, order))
                    .orElseGet(() -> new KeyTaken(
                            findByKey(order.buyer(), order.idempotencyKey()).orElseThrow()));
        } catch (DataAccessException e) {
            if (LockTimeout.caused(e)) {
                return new KeyInProgress();
            }
            throw e;
        }
    }

    private Optional<InsertedRow> insertUnlessTheKeyExists(NewOrder order) {
        return jdbc.sql("""
                        INSERT INTO booking.order_process (hold_id, buyer_id, idempotency_key, request_hash, status,
                                                           deadline_at, correlation_id)
                        VALUES (:hold, :buyer, :key, :hash, 'AUTHORIZING',
                                now() + :milliseconds * INTERVAL '1 millisecond',
                                coalesce(CAST(:request AS UUID), uuidv7()))
                        ON CONFLICT ON CONSTRAINT order_process_idempotency_key DO NOTHING
                        RETURNING id, correlation_id
                        """)
                .param("hold", order.hold().value())
                .param("buyer", order.buyer().value())
                .param("key", order.idempotencyKey())
                .param("hash", order.requestHash())
                .param("milliseconds", order.deadline().toMillis())
                // The id of the request, if there is one, also goes in every message of the purchase
                .param("request", MDC.get("correlationId"))
                .query((row, _) -> new InsertedRow(orderId(row), row.getObject("correlation_id", UUID.class)))
                .optional();
    }

    private Insertion withAttendees(InsertedRow inserted, NewOrder order) {
        jdbc.sql("""
                        INSERT INTO booking.attendee (order_id, position, name)
                        SELECT :order, a.position, a.name
                        FROM unnest(:names) WITH ORDINALITY AS a (name, position)
                        """)
                .param("order", inserted.id().value())
                .param("names", new SqlArrayValue("text", order.attendees().toArray()))
                .update();
        return new Inserted(find(inserted.id(), order.buyer()).orElseThrow(), inserted.correlationId());
    }

    @Override
    public Optional<OrderInProcess> findInProcess(OrderId id) {
        return jdbc.sql("""
                        SELECT o.id, o.hold_id, o.buyer_id, s.show_id, o.status, o.failure_reason, o.version,
                               o.correlation_id
                        FROM booking.order_process o
                        JOIN booking.seat_hold h ON h.id = o.hold_id
                        JOIN booking.section s ON s.id = h.section_id
                        WHERE o.id = :id
                        """)
                .param("id", id.value())
                .query(JdbcOrders::orderInProcess)
                .optional();
    }

    /** With the same message in another open transaction, PostgreSQL waits here until that one ends. */
    @Override
    public boolean saveMessage(ReceivedMessage message) {
        return jdbc.sql("""
                        INSERT INTO booking.order_message (message_id, order_id, type)
                        VALUES (:id, :order, :type)
                        ON CONFLICT ON CONSTRAINT order_message_pkey DO NOTHING
                        """)
                        .param("id", message.id())
                        .param("order", message.order().value())
                        .param("type", message.type().name())
                        .update()
                == 1;
    }

    @Override
    public void markApplied(ReceivedMessage message) {
        jdbc.sql("UPDATE booking.order_message SET applied = true WHERE message_id = :id")
                .param("id", message.id())
                .update();
    }

    @Override
    public boolean move(OrderInProcess order, OrderState next) {
        return jdbc.sql("""
                        UPDATE booking.order_process
                        SET status = :status, failure_reason = :reason, version = version + 1,
                            status_since = now(), stuck_alerted_at = NULL
                        WHERE id = :id AND version = :version
                        """)
                        .param("status", OrderStateRows.status(next))
                        .param("reason", OrderStateRows.failureReason(next))
                        .param("id", order.id().value())
                        .param("version", order.version())
                        .update()
                == 1;
    }

    @Override
    public PaidOrder findPaid(OrderId id) {
        var attendees = jdbc.sql("SELECT name FROM booking.attendee WHERE order_id = :id ORDER BY position")
                .param("id", id.value())
                .query(String.class)
                .list();
        return jdbc.sql("""
                        SELECT w.title, w.venue, w.starts_at, s.name AS section_name
                        FROM booking.order_process o
                        JOIN booking.seat_hold h ON h.id = o.hold_id
                        JOIN booking.section s ON s.id = h.section_id
                        JOIN booking.show w ON w.id = s.show_id
                        WHERE o.id = :id
                        """)
                .param("id", id.value())
                .query((row, _) -> new PaidOrder(
                        row.getString("title"),
                        row.getString("venue"),
                        row.getTimestamp("starts_at").toInstant(),
                        row.getString("section_name"),
                        attendees,
                        List.of()))
                .single();
    }

    private static OrderReading orderReading(ResultSet row, int rowNumber) throws SQLException {
        int quantity = row.getInt("quantity");
        var unitPrice =
                new Money(row.getLong("unit_price_minor_units"), Currency.getInstance(row.getString("currency")));
        return new OrderReading(
                orderId(row),
                new ShowId(row.getObject("show_id", UUID.class)),
                row.getString("title"),
                row.getTimestamp("starts_at").toInstant(),
                row.getString("section_name"),
                quantity,
                unitPrice.times(quantity),
                OrderStateRows.state(row),
                row.getTimestamp("created_at").toInstant());
    }

    private static OrderInProcess orderInProcess(ResultSet row, int rowNumber) throws SQLException {
        return new OrderInProcess(
                orderId(row),
                new HoldId(row.getObject("hold_id", UUID.class)),
                new BuyerId(row.getObject("buyer_id", UUID.class)),
                new ShowId(row.getObject("show_id", UUID.class)),
                OrderStateRows.state(row),
                row.getInt("version"),
                row.getObject("correlation_id", UUID.class));
    }

    private static OrderId orderId(ResultSet row) throws SQLException {
        return new OrderId(row.getObject("id", UUID.class));
    }
}
