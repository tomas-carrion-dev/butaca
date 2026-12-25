package com.butaca.core.ticketing;

import com.butaca.contracts.ticketing.TicketIssueFailed;
import com.butaca.contracts.ticketing.TicketsIssued;
import com.butaca.shared.OrderId;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.transaction.event.TransactionalEventListener;

/** Keeps the messages of Ticketing whose transaction was committed. */
@TestComponent
public class PublishedResults {

    private final List<TicketsIssued> issued = new CopyOnWriteArrayList<>();
    private final List<TicketIssueFailed> failed = new CopyOnWriteArrayList<>();

    @TransactionalEventListener
    void on(TicketsIssued message) {
        issued.add(message);
    }

    @TransactionalEventListener
    void on(TicketIssueFailed message) {
        failed.add(message);
    }

    public List<TicketsIssued> issued(OrderId order) {
        return issued.stream()
                .filter(message -> message.orderId().equals(order))
                .toList();
    }

    public List<TicketIssueFailed> failed(OrderId order) {
        return failed.stream()
                .filter(message -> message.orderId().equals(order))
                .toList();
    }
}
