package com.butaca.core.booking.infrastructure;

import com.butaca.contracts.MessageHeaders;
import com.butaca.contracts.ticketing.TicketIssueFailed;
import com.butaca.contracts.ticketing.TicketsIssued;
import com.butaca.core.booking.application.ApplyOrderMessage;
import com.butaca.core.booking.application.Orders.ReceivedMessage;
import com.butaca.core.booking.domain.OrderMessage;
import com.butaca.shared.OrderId;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/** Tells an order what Ticketing answered. */
@Component
class IssueResultsListener {

    private final ApplyOrderMessage applyOrderMessage;

    IssueResultsListener(ApplyOrderMessage applyOrderMessage) {
        this.applyOrderMessage = applyOrderMessage;
    }

    @ApplicationModuleListener
    void on(TicketsIssued message) {
        apply(message.headers(), message.orderId(), OrderMessage.TICKETS_ISSUED);
    }

    @ApplicationModuleListener
    void on(TicketIssueFailed message) {
        apply(message.headers(), message.orderId(), OrderMessage.TICKET_ISSUE_FAILED);
    }

    private void apply(MessageHeaders headers, OrderId order, OrderMessage type) {
        applyOrderMessage.apply(new ReceivedMessage(headers.messageId(), order, type, headers.correlationId()));
    }
}
