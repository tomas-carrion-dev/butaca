package com.butaca.core.booking.infrastructure;

import com.butaca.core.booking.application.Inventory;
import com.butaca.core.booking.application.Inventory.SeatSelection.Held;
import com.butaca.core.booking.application.Inventory.SeatSelection.NotInSection;
import com.butaca.core.booking.application.Inventory.SeatSelection.Taken;
import com.butaca.core.booking.domain.HoldId;
import com.butaca.core.booking.domain.SalesWindow;
import com.butaca.core.booking.domain.Seat;
import com.butaca.core.booking.domain.SellableSection;
import com.butaca.shared.Money;
import com.butaca.shared.SeatId;
import com.butaca.shared.SectionId;
import com.butaca.shared.ShowId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Collection;
import java.util.Currency;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.SqlArrayValue;
import org.springframework.stereotype.Repository;

@Repository
class JdbcInventory implements Inventory {

    private final JdbcClient jdbc;

    JdbcInventory(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void create(ShowInventory show) {
        int created = jdbc.sql("""
                        INSERT INTO booking.show (id, title, venue, starts_at)
                        VALUES (:id, :title, :venue, :startsAt)
                        ON CONFLICT DO NOTHING
                        """)
                .param("id", show.id().value())
                .param("title", show.title())
                .param("venue", show.venue())
                // The driver does not accept an Instant as a parameter
                .param("startsAt", show.startsAt().atOffset(ZoneOffset.UTC))
                .update();
        if (created == 1) {
            show.sections().forEach(section -> createSection(show.id(), section));
        }
    }

    private void createSection(ShowId show, NewSection section) {
        jdbc.sql("""
                        INSERT INTO booking.section (id, show_id, name, numbered, price_minor_units, currency, capacity)
                        VALUES (:id, :show, :name, :numbered, :price, :currency, :capacity)
                        """)
                .param("id", section.id().value())
                .param("show", show.value())
                .param("name", section.name())
                .param("numbered", section instanceof NewNumberedSection)
                .param("price", section.price().minorUnits())
                .param("currency", section.price().currency().getCurrencyCode())
                .param("capacity", section.capacity())
                .update();
        if (section instanceof NewNumberedSection numbered) {
            createSeats(numbered);
        }
    }

    /** One statement for all of them, because a section can have thousands. */
    private void createSeats(NewNumberedSection section) {
        var seats = section.seats();
        jdbc.sql("""
                        INSERT INTO booking.seat (id, section_id, row_label, number)
                        SELECT s.id, :section, s.row_label, s.number
                        FROM unnest(:ids, :rows, :numbers) AS s (id, row_label, number)
                        """)
                .param("section", section.id().value())
                .param("ids", seatIds(seats.stream().map(Seat::id).toList()))
                .param(
                        "rows",
                        new SqlArrayValue("text", seats.stream().map(Seat::row).toArray()))
                .param(
                        "numbers",
                        new SqlArrayValue(
                                "int4", seats.stream().map(Seat::number).toArray()))
                .update();
    }

    @Override
    public Optional<SectionReading> find(ShowId show, SectionId section) {
        return jdbc.sql("""
                        SELECT s.id, s.numbered, s.price_minor_units, s.currency,
                               p.sales_open_at, w.starts_at, now() AS read_at
                        FROM booking.section s
                        JOIN booking.show w ON w.id = s.show_id
                        JOIN booking.sales_policy p ON p.show_id = s.show_id
                        WHERE s.id = :section AND s.show_id = :show
                        """)
                .param("section", section.value())
                .param("show", show.value())
                .query(JdbcInventory::sectionReading)
                .optional();
    }

    /** The condition and the change are one statement, so two buyers never get the same place. */
    @Override
    public boolean hold(SectionId section, int quantity) {
        return jdbc.sql("""
                        UPDATE booking.section SET held = held + :quantity
                        WHERE id = :section AND :quantity <= capacity - held - sold
                        """)
                        .param("section", section.value())
                        .param("quantity", quantity)
                        .update()
                == 1;
    }

    /** The caller rolls back when a seat is missing, which also frees the ones that were locked. */
    @Override
    public SeatSelection holdSeats(HoldId hold, SectionId section, Set<SeatId> seats) {
        var locked = lockFreeSeats(section, seats);
        if (locked.size() < seats.size()) {
            return whyNotAll(section, seats, locked);
        }
        jdbc.sql("INSERT INTO booking.held_seat (hold_id, seat_id) SELECT :hold, unnest(:ids)")
                .param("hold", hold.value())
                .param("ids", seatIds(seats))
                .update();
        jdbc.sql("UPDATE booking.seat SET hold_id = :hold WHERE id = ANY(:ids)")
                .param("hold", hold.value())
                .param("ids", seatIds(seats))
                .update();
        return new Held(locked);
    }

    /**
     * The order and SKIP LOCKED go together. Locked one by one in the order of the request, two
     * crossed selections would wait for each other until a deadlock.
     */
    private List<Seat> lockFreeSeats(SectionId section, Set<SeatId> seats) {
        return jdbc.sql("""
                        SELECT id, row_label, number
                        FROM booking.seat
                        WHERE section_id = :section AND id = ANY(:ids) AND hold_id IS NULL
                        ORDER BY id
                        FOR UPDATE SKIP LOCKED
                        """)
                .param("section", section.value())
                .param("ids", seatIds(seats))
                .query(SeatRows::seat)
                .list();
    }

    /** Only a rejected request pays for this query. */
    private SeatSelection whyNotAll(SectionId section, Set<SeatId> requested, List<Seat> locked) {
        var existing = jdbc.sql(
                        "SELECT id FROM booking.seat WHERE section_id = :section AND id = ANY(:ids) ORDER BY id")
                .param("section", section.value())
                .param("ids", seatIds(requested))
                .query((row, _) -> new SeatId(row.getObject("id", UUID.class)))
                .list();
        if (existing.size() < requested.size()) {
            return new NotInSection();
        }
        var free = locked.stream().map(Seat::id).toList();
        return new Taken(existing.stream().filter(seat -> !free.contains(seat)).toList());
    }

    @Override
    public void giveBack(SectionId section, int quantity) {
        jdbc.sql("UPDATE booking.section SET held = held - :quantity WHERE id = :section")
                .param("section", section.value())
                .param("quantity", quantity)
                .update();
    }

    @Override
    public void sell(SectionId section, int quantity) {
        jdbc.sql("UPDATE booking.section SET held = held - :quantity, sold = sold + :quantity WHERE id = :section")
                .param("section", section.value())
                .param("quantity", quantity)
                .update();
    }

    @Override
    public void giveBackSold(SectionId section, int quantity) {
        jdbc.sql("UPDATE booking.section SET sold = sold - :quantity WHERE id = :section")
                .param("section", section.value())
                .param("quantity", quantity)
                .update();
    }

    @Override
    public void giveBackSeats(List<HoldId> holds) {
        jdbc.sql("UPDATE booking.seat SET hold_id = NULL WHERE hold_id = ANY(:holds)")
                .param(
                        "holds",
                        new SqlArrayValue(
                                "uuid", holds.stream().map(HoldId::value).toArray()))
                .update();
    }

    @Override
    public List<AvailablePlaces> availability(ShowId show) {
        return jdbc.sql("""
                        SELECT s.id,
                               s.capacity - s.held - s.sold - coalesce(cardinality(t.ids), 0) AS available,
                               coalesce(t.ids, '{}') AS taken
                        FROM booking.section s
                        LEFT JOIN LATERAL (
                          SELECT array_agg(id ORDER BY id) AS ids
                          FROM booking.seat
                          WHERE section_id = s.id AND hold_id IS NOT NULL
                        ) t ON true
                        WHERE s.show_id = :show
                        ORDER BY s.id
                        """)
                .param("show", show.value())
                .query(JdbcInventory::availablePlaces)
                .list();
    }

    private static AvailablePlaces availablePlaces(ResultSet row, int rowNumber) throws SQLException {
        var taken = (UUID[]) row.getArray("taken").getArray();
        return new AvailablePlaces(
                new SectionId(row.getObject("id", UUID.class)),
                row.getInt("available"),
                Arrays.stream(taken).map(SeatId::new).toList());
    }

    private static SqlArrayValue seatIds(Collection<SeatId> seats) {
        return new SqlArrayValue("uuid", seats.stream().map(SeatId::value).toArray());
    }

    private static SectionReading sectionReading(ResultSet row, int rowNumber) throws SQLException {
        var section = new SellableSection(
                new SectionId(row.getObject("id", UUID.class)),
                row.getBoolean("numbered"),
                new Money(row.getLong("price_minor_units"), Currency.getInstance(row.getString("currency"))),
                new SalesWindow(instant(row, "sales_open_at"), instant(row, "starts_at")));
        return new SectionReading(section, instant(row, "read_at"));
    }

    private static Instant instant(ResultSet row, String column) throws SQLException {
        return row.getTimestamp(column).toInstant();
    }
}
