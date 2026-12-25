package com.butaca.core.booking.infrastructure;

import com.butaca.core.booking.application.Inventory;
import com.butaca.core.booking.domain.SalesWindow;
import com.butaca.core.booking.domain.SellableSection;
import com.butaca.shared.Money;
import com.butaca.shared.SectionId;
import com.butaca.shared.ShowId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Currency;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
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
                        INSERT INTO booking.show (id, sales_open_at, starts_at)
                        VALUES (:id, :salesOpenAt, :startsAt)
                        ON CONFLICT DO NOTHING
                        """)
                .param("id", show.id().value())
                // The driver does not accept an Instant as a parameter
                .param("salesOpenAt", show.salesWindow().salesOpenAt().atOffset(ZoneOffset.UTC))
                .param("startsAt", show.salesWindow().startsAt().atOffset(ZoneOffset.UTC))
                .update();
        if (created == 1) {
            show.sections().forEach(section -> createSection(show.id(), section));
        }
    }

    private void createSection(ShowId show, NewSection section) {
        jdbc.sql("""
                        INSERT INTO booking.section (id, show_id, numbered, price_minor_units, currency, capacity)
                        VALUES (:id, :show, :numbered, :price, :currency, :capacity)
                        """)
                .param("id", section.id().value())
                .param("show", show.value())
                .param("numbered", section.numbered())
                .param("price", section.price().minorUnits())
                .param("currency", section.price().currency().getCurrencyCode())
                .param("capacity", section.capacity())
                .update();
    }

    @Override
    public Optional<SectionReading> find(ShowId show, SectionId section) {
        return jdbc.sql("""
                        SELECT s.id, s.numbered, s.price_minor_units, s.currency,
                               w.sales_open_at, w.starts_at, now() AS read_at
                        FROM booking.section s
                        JOIN booking.show w ON w.id = s.show_id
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

    @Override
    public void giveBack(SectionId section, int quantity) {
        jdbc.sql("UPDATE booking.section SET held = held - :quantity WHERE id = :section")
                .param("section", section.value())
                .param("quantity", quantity)
                .update();
    }

    @Override
    public List<AvailablePlaces> availability(ShowId show) {
        return jdbc.sql("""
                        SELECT id, capacity - held - sold AS available
                        FROM booking.section
                        WHERE show_id = :show
                        ORDER BY id
                        """)
                .param("show", show.value())
                .query((row, _) ->
                        new AvailablePlaces(new SectionId(row.getObject("id", UUID.class)), row.getInt("available")))
                .list();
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
