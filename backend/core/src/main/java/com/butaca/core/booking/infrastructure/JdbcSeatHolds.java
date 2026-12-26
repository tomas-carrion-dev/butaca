package com.butaca.core.booking.infrastructure;

import com.butaca.core.booking.application.HoldReading;
import com.butaca.core.booking.application.SeatHolds;
import com.butaca.core.booking.application.SeatHolds.Insertion.Inserted;
import com.butaca.core.booking.application.SeatHolds.Insertion.KeyInProgress;
import com.butaca.core.booking.application.SeatHolds.Insertion.KeyTaken;
import com.butaca.core.booking.application.SeatHolds.Locking.LockInProgress;
import com.butaca.core.booking.application.SeatHolds.Locking.Locked;
import com.butaca.core.booking.application.SeatHolds.Locking.NotLocked;
import com.butaca.core.booking.domain.HoldId;
import com.butaca.core.booking.domain.HoldStatus;
import com.butaca.core.booking.domain.SeatHold;
import com.butaca.shared.BuyerId;
import com.butaca.shared.Money;
import com.butaca.shared.SectionId;
import com.butaca.shared.ShowId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Currency;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcSeatHolds implements SeatHolds {

    private static final String SELECT_HOLD = """
            SELECT h.id, s.show_id, h.section_id, h.quantity, h.unit_price_minor_units, h.currency,
                   h.status, h.expires_at, s.numbered, now() AS read_at
            FROM booking.seat_hold h
            JOIN booking.section s ON s.id = h.section_id
            """;

    private final JdbcClient jdbc;

    /** @param reading still without its seats */
    private record SavedHold(HoldReading reading, boolean numbered) {}

    JdbcSeatHolds(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<HoldReading> findByKey(BuyerId buyer, UUID idempotencyKey) {
        return jdbc.sql(SELECT_HOLD + "WHERE h.buyer_id = :buyer AND h.idempotency_key = :key")
                .param("buyer", buyer.value())
                .param("key", idempotencyKey)
                .query(JdbcSeatHolds::savedHold)
                .optional()
                .map(this::withSeats);
    }

    @Override
    public Optional<HoldReading> find(HoldId id, BuyerId buyer) {
        return jdbc.sql(SELECT_HOLD + "WHERE h.id = :id AND h.buyer_id = :buyer")
                .param("id", id.value())
                .param("buyer", buyer.value())
                .query(JdbcSeatHolds::savedHold)
                .optional()
                .map(this::withSeats);
    }

    /** They stay after the hold ends, so this also works for an expired or released one. */
    private HoldReading withSeats(SavedHold saved) {
        var reading = saved.reading();
        if (!saved.numbered()) {
            return reading;
        }
        return reading.withSeats(jdbc.sql("""
                        SELECT s.id, s.row_label, s.number
                        FROM booking.held_seat h
                        JOIN booking.seat s ON s.id = h.seat_id
                        WHERE h.hold_id = :hold
                        """)
                .param("hold", reading.hold().id().value())
                .query(SeatRows::seat)
                .list());
    }

    /** With the same key in another open transaction, PostgreSQL waits here until that one ends. */
    @Override
    public Insertion insert(NewHold hold) {
        try {
            return insertUnlessTheKeyExists(hold).<Insertion>map(Inserted::new).orElseGet(KeyTaken::new);
        } catch (DataAccessException e) {
            if (LockTimeout.caused(e)) {
                return new KeyInProgress();
            }
            throw e;
        }
    }

    private Optional<HoldReading> insertUnlessTheKeyExists(NewHold hold) {
        return jdbc.sql("""
                        INSERT INTO booking.seat_hold (buyer_id, idempotency_key, section_id, quantity,
                                                       unit_price_minor_units, currency, status, expires_at)
                        VALUES (:buyer, :key, :section, :quantity, :unitPrice, :currency, 'ACTIVE',
                                now() + :milliseconds * INTERVAL '1 millisecond')
                        ON CONFLICT ON CONSTRAINT seat_hold_idempotency_key DO NOTHING
                        RETURNING id, CAST(:show AS UUID) AS show_id, section_id, quantity,
                                  unit_price_minor_units, currency, status, expires_at, now() AS read_at
                        """)
                .param("buyer", hold.buyer().value())
                .param("key", hold.idempotencyKey())
                .param("section", hold.section().id().value())
                .param("quantity", hold.quantity())
                .param("unitPrice", hold.section().price().minorUnits())
                .param("currency", hold.section().price().currency().getCurrencyCode())
                .param("milliseconds", hold.duration().toMillis())
                .param("show", hold.show().value())
                .query(JdbcSeatHolds::holdReading)
                .optional();
    }

    /** A hold whose time is over ends as expired, even if the job has not run: the buyer may have seen it so. */
    @Override
    public Optional<HeldPlaces> release(HoldId id, BuyerId buyer) {
        return jdbc.sql("""
                        UPDATE booking.seat_hold h
                        SET status = CASE WHEN h.expires_at <= now() THEN 'EXPIRED' ELSE 'RELEASED' END
                        FROM booking.section s
                        WHERE h.id = :id AND h.buyer_id = :buyer AND h.status = 'ACTIVE' AND s.id = h.section_id
                        RETURNING h.id, h.buyer_id, s.show_id, h.section_id, s.numbered, h.quantity
                        """)
                .param("id", id.value())
                .param("buyer", buyer.value())
                .query(JdbcSeatHolds::heldPlaces)
                .optional();
    }

    @Override
    public Locking lock(HoldId id, BuyerId buyer) {
        try {
            return jdbc.sql("""
                            UPDATE booking.seat_hold h SET status = 'LOCKED'
                            FROM booking.section s
                            WHERE h.id = :id AND h.buyer_id = :buyer AND h.status = 'ACTIVE' AND h.expires_at > now()
                              AND s.id = h.section_id
                            RETURNING h.id, h.buyer_id, s.show_id, h.section_id, s.numbered, h.quantity
                            """)
                    .param("id", id.value())
                    .param("buyer", buyer.value())
                    .query(JdbcSeatHolds::heldPlaces)
                    .optional()
                    .<Locking>map(Locked::new)
                    .orElseGet(NotLocked::new);
        } catch (DataAccessException e) {
            if (LockTimeout.caused(e)) {
                return new LockInProgress();
            }
            throw e;
        }
    }

    @Override
    public HeldPlaces sell(HoldId id) {
        return move(id, HoldStatus.LOCKED, HoldStatus.SOLD);
    }

    @Override
    public HeldPlaces releaseLocked(HoldId id) {
        return move(id, HoldStatus.LOCKED, HoldStatus.RELEASED);
    }

    @Override
    public HeldPlaces releaseSold(HoldId id) {
        return move(id, HoldStatus.SOLD, HoldStatus.RELEASED);
    }

    /** Only its order moves a locked or sold hold. Another status is a bug, and the order must not go on. */
    private HeldPlaces move(HoldId id, HoldStatus from, HoldStatus to) {
        return jdbc.sql("""
                        UPDATE booking.seat_hold h SET status = :to
                        FROM booking.section s
                        WHERE h.id = :id AND h.status = :from AND s.id = h.section_id
                        RETURNING h.id, h.buyer_id, s.show_id, h.section_id, s.numbered, h.quantity
                        """)
                .param("id", id.value())
                .param("from", from.name())
                .param("to", to.name())
                .query(JdbcSeatHolds::heldPlaces)
                .optional()
                .orElseThrow(() -> new IllegalStateException("Hold %s is not %s".formatted(id.value(), from)));
    }

    /** MATERIALIZED: the selection runs once, so it never takes more than the limit. */
    @Override
    public List<HeldPlaces> expire(int limit) {
        return jdbc.sql("""
                        WITH expired AS MATERIALIZED (
                          SELECT id
                          FROM booking.seat_hold
                          WHERE status = 'ACTIVE' AND expires_at <= now()
                          ORDER BY expires_at
                          LIMIT :limit
                          FOR UPDATE SKIP LOCKED
                        )
                        UPDATE booking.seat_hold h SET status = 'EXPIRED'
                        FROM expired, booking.section s
                        WHERE h.id = expired.id AND s.id = h.section_id
                        RETURNING h.id, h.buyer_id, s.show_id, h.section_id, s.numbered, h.quantity
                        """)
                .param("limit", limit)
                .query(JdbcSeatHolds::heldPlaces)
                .list();
    }

    private static HeldPlaces heldPlaces(ResultSet row, int rowNumber) throws SQLException {
        return new HeldPlaces(
                new HoldId(row.getObject("id", UUID.class)),
                new BuyerId(row.getObject("buyer_id", UUID.class)),
                new ShowId(row.getObject("show_id", UUID.class)),
                new SectionId(row.getObject("section_id", UUID.class)),
                row.getBoolean("numbered"),
                row.getInt("quantity"));
    }

    private static SavedHold savedHold(ResultSet row, int rowNumber) throws SQLException {
        return new SavedHold(holdReading(row, rowNumber), row.getBoolean("numbered"));
    }

    private static HoldReading holdReading(ResultSet row, int rowNumber) throws SQLException {
        var hold = new SeatHold(
                new HoldId(row.getObject("id", UUID.class)),
                new ShowId(row.getObject("show_id", UUID.class)),
                new SectionId(row.getObject("section_id", UUID.class)),
                List.of(),
                row.getInt("quantity"),
                new Money(row.getLong("unit_price_minor_units"), Currency.getInstance(row.getString("currency"))),
                HoldStatus.valueOf(row.getString("status")),
                row.getTimestamp("expires_at").toInstant());
        return new HoldReading(hold, row.getTimestamp("read_at").toInstant());
    }
}
