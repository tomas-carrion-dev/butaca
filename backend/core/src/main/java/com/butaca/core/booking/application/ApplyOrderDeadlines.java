package com.butaca.core.booking.application;

import com.butaca.core.booking.application.Orders.ReceivedMessage;
import com.butaca.core.booking.application.UnfinishedOrders.OverdueOrder;
import com.butaca.core.booking.domain.OrderMessage;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Gives up the orders whose authorization did not arrive in time. Several instances can run at once. */
@Service
public class ApplyOrderDeadlines {

    private static final Logger LOG = LoggerFactory.getLogger(ApplyOrderDeadlines.class);

    private final UnfinishedOrders orders;
    private final ApplyOrderMessage applyOrderMessage;
    private final BookingProperties properties;

    ApplyOrderDeadlines(UnfinishedOrders orders, ApplyOrderMessage applyOrderMessage, BookingProperties properties) {
        this.orders = orders;
        this.applyOrderMessage = applyOrderMessage;
        this.properties = properties;
    }

    /** Each batch starts after the one before, so orders that always fail do not hide the rest. */
    public void apply() {
        @Nullable OverdueOrder last = null;
        List<OverdueOrder> batch;
        do {
            batch = orders.findOverdue(last, properties.orderBatchSize());
            for (OverdueOrder order : batch) {
                tell(order);
                last = order;
            }
        } while (batch.size() == properties.orderBatchSize());
    }

    /**
     * In a transaction of its own. An order has one deadline, so its own id also identifies this
     * message, and two instances that find the same order save it once.
     */
    private void tell(OverdueOrder order) {
        try {
            applyOrderMessage.apply(new ReceivedMessage(
                    order.id().value(), order.id(), OrderMessage.DEADLINE_PASSED, order.correlationId()));
        } catch (RuntimeException e) {
            LOG.warn(
                    "The deadline of order {} could not be applied. It will be tried again. Correlation id {}",
                    order.id().value(),
                    order.correlationId(),
                    e);
        }
    }
}
