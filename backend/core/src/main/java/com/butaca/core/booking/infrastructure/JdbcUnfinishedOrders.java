package com.butaca.core.booking.infrastructure;

import com.butaca.core.booking.application.UnfinishedOrders;
import com.butaca.shared.OrderId;
import com.butaca.shared.ShowId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Each search has its own partial index, with the same conditions. */
@Repository
class JdbcUnfinishedOrders implements UnfinishedOrders {

    private final JdbcClient jdbc;

    JdbcUnfinishedOrders(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** The locks end with this statement. They only serve to skip the orders that someone is moving. */
    @Override
    public List<OverdueOrder> findOverdue(@Nullable OverdueOrder after, int limit) {
        var query = jdbc.sql("""
                        SELECT id, deadline_at, correlation_id
                        FROM booking.order_process
                        WHERE status = 'AUTHORIZING' AND deadline_at <= now() %s
                        ORDER BY deadline_at, id
                        LIMIT :limit
                        FOR UPDATE SKIP LOCKED
                        """.formatted(after == null ? "" : "AND (deadline_at, id) > (:deadline, :id)"))
                .param("limit", limit);
        return (after == null
                        ? query
                        : query.param("deadline", Timestamp.from(after.deadline()))
                                .param("id", after.id().value()))
                .query(JdbcUnfinishedOrders::overdueOrder)
                .list();
    }

    /** MATERIALIZED: the selection runs once, so it never takes more than the limit. */
    @Override
    public List<StuckOrder> takeStuck(Duration age, int limit) {
        return jdbc.sql("""
                        WITH stuck AS MATERIALIZED (
                          SELECT id
                          FROM booking.order_process
                          WHERE status IN ('CAPTURING', 'VOIDING', 'ISSUING', 'REFUNDING')
                            AND stuck_alerted_at IS NULL
                            AND status_since <= now() - :age * INTERVAL '1 millisecond'
                          ORDER BY status_since
                          LIMIT :limit
                          FOR UPDATE SKIP LOCKED
                        )
                        UPDATE booking.order_process o SET stuck_alerted_at = now()
                        FROM stuck, booking.seat_hold h, booking.section s
                        WHERE o.id = stuck.id AND h.id = o.hold_id AND s.id = h.section_id
                        RETURNING o.id, s.show_id, o.status, o.status_since, o.correlation_id
                        """)
                .param("age", age.toMillis())
                .param("limit", limit)
                .query(JdbcUnfinishedOrders::stuckOrder)
                .list();
    }

    private static OverdueOrder overdueOrder(ResultSet row, int rowNumber) throws SQLException {
        return new OverdueOrder(
                new OrderId(row.getObject("id", UUID.class)),
                row.getTimestamp("deadline_at").toInstant(),
                row.getObject("correlation_id", UUID.class));
    }

    private static StuckOrder stuckOrder(ResultSet row, int rowNumber) throws SQLException {
        return new StuckOrder(
                new OrderId(row.getObject("id", UUID.class)),
                new ShowId(row.getObject("show_id", UUID.class)),
                row.getString("status"),
                row.getTimestamp("status_since").toInstant(),
                row.getObject("correlation_id", UUID.class));
    }
}
