package com.butaca.core.booking.application;

import com.butaca.shared.BuyerId;
import com.butaca.shared.OrderId;
import java.util.Optional;
import org.springframework.stereotype.Service;

/** Shows a buyer one of their orders. */
@Service
public class FindOrder {

    private final Orders orders;

    FindOrder(Orders orders) {
        this.orders = orders;
    }

    /** Empty also when the order belongs to another buyer. */
    public Optional<OrderReading> find(OrderId id, BuyerId buyer) {
        return orders.find(id, buyer);
    }
}
