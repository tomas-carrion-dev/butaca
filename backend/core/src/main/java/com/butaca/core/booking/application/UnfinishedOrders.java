package com.butaca.core.booking.application;

import com.butaca.shared.OrderId;
import com.butaca.shared.ShowId;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Port: the orders that nobody has moved in time. */
public interface UnfinishedOrders {

    /**
     * The ones that still wait for their authorization after the deadline, oldest first. It leaves out
     * the ones that someone is moving now.
     *
     * @param after the last order of the batch before. Null for the first batch
     */
    List<OverdueOrder> findOverdue(@Nullable OverdueOrder after, int limit);

    /** The ones that have waited this long for Payments or Ticketing. Each one is returned only once. */
    List<StuckOrder> takeStuck(Duration age, int limit);

    record OverdueOrder(OrderId id, Instant deadline, UUID correlationId) {}

    record StuckOrder(OrderId id, ShowId show, String status, Instant since, UUID correlationId) {}
}
