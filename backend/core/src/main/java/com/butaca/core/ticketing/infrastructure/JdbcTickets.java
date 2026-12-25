package com.butaca.core.ticketing.infrastructure;

import com.butaca.core.ticketing.application.CheckInResult.Accepted;
import com.butaca.core.ticketing.application.ConfirmedOrder;
import com.butaca.core.ticketing.application.ConfirmedOrder.NewTicket;
import com.butaca.core.ticketing.application.Seat;
import com.butaca.core.ticketing.application.ShowInfo;
import com.butaca.core.ticketing.application.Ticket;
import com.butaca.core.ticketing.application.TicketCredential;
import com.butaca.core.ticketing.application.TicketId;
import com.butaca.core.ticketing.application.TicketStatus;
import com.butaca.core.ticketing.application.Tickets;
import com.butaca.shared.BuyerId;
import com.butaca.shared.OrderId;
import com.butaca.shared.SeatId;
import com.butaca.shared.ShowId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcTickets implements Tickets {

    private final JdbcClient jdbc;

    JdbcTickets(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * ORDER BY: two orders with the same seats insert them in the same order. Without it, each one can
     * wait for a seat of the other, and that is a deadlock.
     */
    @Override
    public int issue(ConfirmedOrder order) {
        return jdbc.sql("""
                        INSERT INTO ticketing.ticket (order_id, position, buyer_id, show_id, show_title, venue,
                                                      show_starts_at, section_name, seat_id, seat_row, seat_number,
                                                      attendee_name, status)
                        SELECT :order, t.position, :buyer, :show, :title, :venue, :startsAt, :section,
                               t.seat_id, t.seat_row, t.seat_number, t.attendee_name, 'VALID'
                        FROM unnest(CAST(:seatIds AS UUID[]), CAST(:rows AS TEXT[]), CAST(:numbers AS INTEGER[]),
                                    CAST(:attendees AS TEXT[]))
                             WITH ORDINALITY AS t (seat_id, seat_row, seat_number, attendee_name, position)
                        ORDER BY t.seat_id, t.position
                        ON CONFLICT DO NOTHING
                        """)
                .param("order", order.id().value())
                .param("buyer", order.buyer().value())
                .param("show", order.show().id().value())
                .param("title", order.show().title())
                .param("venue", order.show().venue())
                // The driver does not accept an Instant as a parameter
                .param("startsAt", order.show().startsAt().atOffset(ZoneOffset.UTC))
                .param("section", order.sectionName())
                .param("seatIds", ofSeats(order, seat -> seat.id().value().toString()))
                .param("rows", ofSeats(order, Seat::row))
                .param("numbers", ofSeats(order, seat -> String.valueOf(seat.number())))
                .param(
                        "attendees",
                        order.tickets().stream().map(NewTicket::attendeeName).toArray(String[]::new))
                .update();
    }

    /** One element for each ticket, null if it has no seat. */
    private static @Nullable String[] ofSeats(ConfirmedOrder order, Function<Seat, String> value) {
        return order.tickets().stream()
                .map(NewTicket::seat)
                .map(seat -> seat == null ? null : value.apply(seat))
                .toArray(String[]::new);
    }

    @Override
    public int countOf(OrderId order) {
        return jdbc.sql("SELECT count(*) FROM ticketing.ticket WHERE order_id = :order")
                .param("order", order.value())
                .query(Integer.class)
                .single();
    }

    @Override
    public void deleteAllOf(OrderId order) {
        jdbc.sql("DELETE FROM ticketing.ticket WHERE order_id = :order")
                .param("order", order.value())
                .update();
    }

    @Override
    public List<Ticket> findOf(BuyerId buyer, @Nullable TicketId after, int limit) {
        var query = jdbc.sql("""
                        SELECT id, order_id, show_id, show_title, venue, show_starts_at, section_name,
                               seat_id, seat_row, seat_number, attendee_name, status
                        FROM ticketing.ticket
                        WHERE buyer_id = :buyer %s
                        ORDER BY id DESC
                        LIMIT :limit
                        """.formatted(after == null ? "" : "AND id < :after"))
                .param("buyer", buyer.value())
                .param("limit", limit);
        return (after == null ? query : query.param("after", after.value()))
                .query(JdbcTickets::ticket)
                .list();
    }

    @Override
    public Optional<TicketCredential> findCredential(TicketId id, BuyerId buyer) {
        return jdbc.sql("SELECT credential_version FROM ticketing.ticket WHERE id = :id AND buyer_id = :buyer")
                .param("id", id.value())
                .param("buyer", buyer.value())
                .query((row, _) -> new TicketCredential(id, row.getInt("credential_version")))
                .optional();
    }

    /** The conditions and the change are one statement, so two people never enter with one ticket. */
    @Override
    public Optional<Accepted> checkIn(TicketCredential credential, ShowId show, UUID device) {
        return jdbc.sql("""
                        UPDATE ticketing.ticket
                        SET status = 'USED', checked_in_at = now(), checked_in_device_id = :device
                        WHERE id = :id AND credential_version = :version AND show_id = :show AND status = 'VALID'
                        RETURNING id, attendee_name, section_name, seat_id, seat_row, seat_number, checked_in_at
                        """)
                .param("device", device)
                .param("id", credential.ticket().value())
                .param("version", credential.version())
                .param("show", show.value())
                .query((row, _) -> new Accepted(
                        new TicketId(row.getObject("id", UUID.class)),
                        row.getString("attendee_name"),
                        row.getString("section_name"),
                        seat(row),
                        instant(row, "checked_in_at")))
                .optional();
    }

    @Override
    public Optional<Usage> findUsage(TicketCredential credential) {
        return jdbc.sql("""
                        SELECT show_id, checked_in_at, checked_in_device_id
                        FROM ticketing.ticket
                        WHERE id = :id AND credential_version = :version
                        """)
                .param("id", credential.ticket().value())
                .param("version", credential.version())
                .query((row, _) -> new Usage(new ShowId(row.getObject("show_id", UUID.class)), firstCheckIn(row)))
                .optional();
    }

    private static @Nullable CheckIn firstCheckIn(ResultSet row) throws SQLException {
        var device = row.getObject("checked_in_device_id", UUID.class);
        return device == null ? null : new CheckIn(instant(row, "checked_in_at"), device);
    }

    private static Ticket ticket(ResultSet row, int rowNumber) throws SQLException {
        return new Ticket(
                new TicketId(row.getObject("id", UUID.class)),
                new OrderId(row.getObject("order_id", UUID.class)),
                new ShowInfo(
                        new ShowId(row.getObject("show_id", UUID.class)),
                        row.getString("show_title"),
                        row.getString("venue"),
                        instant(row, "show_starts_at")),
                row.getString("section_name"),
                seat(row),
                row.getString("attendee_name"),
                TicketStatus.valueOf(row.getString("status")));
    }

    private static @Nullable Seat seat(ResultSet row) throws SQLException {
        var id = row.getObject("seat_id", UUID.class);
        return id == null ? null : new Seat(new SeatId(id), row.getString("seat_row"), row.getInt("seat_number"));
    }

    private static Instant instant(ResultSet row, String column) throws SQLException {
        return row.getTimestamp(column).toInstant();
    }
}
