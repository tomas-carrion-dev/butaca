package com.butaca.core.ticketing.infrastructure;

import com.butaca.contracts.MessageHeaders;
import com.butaca.contracts.ticketing.TicketIssueFailed;
import com.butaca.contracts.ticketing.TicketsIssued;
import com.butaca.core.ticketing.application.IssueResults;
import com.butaca.shared.OrderId;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
class PublishedIssueResults implements IssueResults {

    private final ApplicationEventPublisher events;
    private final JdbcClient jdbc;

    PublishedIssueResults(ApplicationEventPublisher events, JdbcClient jdbc) {
        this.events = events;
        this.jdbc = jdbc;
    }

    @Override
    public void issued(OrderId order, UUID correlationId) {
        events.publishEvent(new TicketsIssued(headers(correlationId), order));
    }

    @Override
    public void failed(OrderId order, UUID correlationId) {
        events.publishEvent(new TicketIssueFailed(headers(correlationId), order));
    }

    private MessageHeaders headers(UUID correlationId) {
        return jdbc.sql("SELECT uuidv7() AS message_id, now() AS occurred_at")
                .query((row, _) -> new MessageHeaders(
                        row.getObject("message_id", UUID.class),
                        row.getTimestamp("occurred_at").toInstant(),
                        correlationId))
                .single();
    }
}
