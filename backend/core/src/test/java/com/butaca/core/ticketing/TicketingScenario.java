package com.butaca.core.ticketing;

import static com.butaca.core.programs.ButacaModule.TICKETING;

import com.butaca.core.invariants.CheckedShow;
import com.butaca.core.invariants.Invariants;
import com.butaca.core.programs.ModuleDatabases;
import com.butaca.core.ticketing.application.ConfirmedOrder;
import com.butaca.core.ticketing.application.FindCredential;
import com.butaca.core.ticketing.application.IssueTickets;
import com.butaca.core.ticketing.application.TicketId;
import com.butaca.shared.OrderId;
import com.butaca.shared.ShowId;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Issues tickets, and reads the final state from the database. */
@TestComponent
public class TicketingScenario {

    private final IssueTickets issueTickets;
    private final FindCredential findCredential;
    private final ModuleDatabases databases;
    private final JdbcClient jdbc;

    TicketingScenario(IssueTickets issueTickets, FindCredential findCredential, ModuleDatabases databases) {
        this.issueTickets = issueTickets;
        this.findCredential = findCredential;
        this.databases = databases;
        this.jdbc = databases.of(TICKETING);
    }

    public ConfirmedOrder issue(OrderBuilder builder) {
        var order = builder.build();
        issueTickets.issue(order, UUID.randomUUID());
        return order;
    }

    /** Tickets without seats that are already there, without the message that says so. */
    public void saveTickets(OrderId order, ShowId show, int quantity) {
        jdbc.sql("""
                        INSERT INTO ticketing.ticket (order_id, position, buyer_id, show_id, show_title, venue,
                                                      show_starts_at, section_name, attendee_name, status)
                        SELECT :order, position, gen_random_uuid(), :show, 'Example Show', 'Example Hall', now(),
                               'Floor', 'Example Person', 'VALID'
                        FROM generate_series(1, :quantity) AS position
                        """)
                .param("order", order.value())
                .param("show", show.value())
                .param("quantity", quantity)
                .update();
    }

    /** In the order of the tickets of the order. */
    public List<TicketId> ticketsOf(OrderId order) {
        return jdbc.sql("SELECT id FROM ticketing.ticket WHERE order_id = ? ORDER BY position")
                .param(order.value())
                .query((row, _) -> new TicketId(row.getObject("id", UUID.class)))
                .list();
    }

    /** Invariant 4. The orders of these tickets are not in Booking. */
    public void assertTicketsAddUp(ShowId show) {
        new Invariants(databases.only(TICKETING)).assertHold(CheckedShow.withoutBooking(show));
    }

    /** The content of the QR code of the first ticket. */
    public String codeOf(ConfirmedOrder order) {
        return findCredential
                .find(ticketsOf(order.id()).getFirst(), order.buyer())
                .orElseThrow();
    }
}
