package com.butaca.core.booking.application;

import com.butaca.core.booking.application.UnfinishedOrders.StuckOrder;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Tells a person about the orders that do not move, once for each status. It changes nothing in them,
 * because only Payments knows what happened with the money. Several instances can run at once.
 */
@Service
public class ReportStuckOrders {

    private static final Logger LOG = LoggerFactory.getLogger(ReportStuckOrders.class);

    private final UnfinishedOrders orders;
    private final TransactionOperations transaction;
    private final BookingProperties properties;

    ReportStuckOrders(UnfinishedOrders orders, TransactionOperations transaction, BookingProperties properties) {
        this.orders = orders;
        this.transaction = transaction;
        this.properties = properties;
    }

    public void report() {
        int reported;
        do {
            reported = transaction.execute(_ -> reportBatch());
        } while (reported == properties.orderBatchSize());
    }

    /** It logs before the commit: if the process stops in between, the order is reported again and not lost. */
    private int reportBatch() {
        List<StuckOrder> stuck = orders.takeStuck(properties.stuckAfter(), properties.orderBatchSize());
        stuck.forEach(order -> LOG.error(
                "Order {} of show {} has been {} since {}. Correlation id {}",
                order.id().value(),
                order.show().value(),
                order.status(),
                order.since(),
                order.correlationId()));
        return stuck.size();
    }
}
