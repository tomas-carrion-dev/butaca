package com.butaca.core.ticketing.application;

import com.butaca.shared.OrderId;
import java.util.UUID;

/** Port: tells the rest of the system how the issuing of an order ended. */
public interface IssueResults {

    void issued(OrderId order, UUID correlationId);

    /** The tickets can never be issued, so the order must be refunded. */
    void failed(OrderId order, UUID correlationId);
}
