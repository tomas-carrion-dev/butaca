package com.butaca.core.ticketing;

import com.butaca.core.ticketing.application.ConfirmedOrder;
import com.butaca.core.ticketing.application.FindCredential;
import com.butaca.core.ticketing.application.IssueTickets;
import com.butaca.core.ticketing.application.TicketId;
import com.butaca.shared.OrderId;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Issues tickets, and reads the final state from the database. */
@TestComponent
public class TicketingScenario {

    private final IssueTickets issueTickets;
    private final FindCredential findCredential;
    private final JdbcClient jdbc;

    TicketingScenario(IssueTickets issueTickets, FindCredential findCredential, JdbcClient jdbc) {
        this.issueTickets = issueTickets;
        this.findCredential = findCredential;
        this.jdbc = jdbc;
    }

    public ConfirmedOrder issue(OrderBuilder builder) {
        var order = builder.build();
        issueTickets.issue(order, UUID.randomUUID());
        return order;
    }

    /** In the order of the tickets of the order. */
    public List<TicketId> ticketsOf(OrderId order) {
        return jdbc.sql("SELECT id FROM ticketing.ticket WHERE order_id = ? ORDER BY position")
                .param(order.value())
                .query((row, _) -> new TicketId(row.getObject("id", UUID.class)))
                .list();
    }

    /** The content of the QR code of the first ticket. */
    public String codeOf(ConfirmedOrder order) {
        return findCredential
                .find(ticketsOf(order.id()).getFirst(), order.buyer())
                .orElseThrow();
    }
}
