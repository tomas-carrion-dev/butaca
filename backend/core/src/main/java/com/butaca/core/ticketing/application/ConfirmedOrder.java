package com.butaca.core.ticketing.application;

import com.butaca.shared.BuyerId;
import com.butaca.shared.OrderId;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** A paid order, with the tickets to issue in their order. */
public record ConfirmedOrder(OrderId id, BuyerId buyer, ShowInfo show, String sectionName, List<NewTicket> tickets) {

    public ConfirmedOrder {
        tickets = List.copyOf(tickets);
    }

    /**
     * @param attendeeName personal data
     * @param seat null in a general admission section
     */
    public record NewTicket(String attendeeName, @Nullable Seat seat) {

        /** Leaves the name out, because personal data is never logged. */
        @Override
        public String toString() {
            return "NewTicket[seat=%s]".formatted(seat);
        }
    }
}
