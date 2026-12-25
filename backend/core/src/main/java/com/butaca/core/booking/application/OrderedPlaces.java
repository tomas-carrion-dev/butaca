package com.butaca.core.booking.application;

import com.butaca.core.booking.domain.HoldId;
import com.butaca.core.booking.domain.Seat;
import java.util.List;
import org.springframework.stereotype.Component;

/** The places of an order: its hold and the inventory always change together. */
@Component
class OrderedPlaces {

    private final SeatHolds holds;
    private final Inventory inventory;
    private final ReturnPlaces returnPlaces;

    OrderedPlaces(SeatHolds holds, Inventory inventory, ReturnPlaces returnPlaces) {
        this.holds = holds;
        this.inventory = inventory;
        this.returnPlaces = returnPlaces;
    }

    /** A sold seat keeps its hold, which already makes it unavailable. Counting it too would take it twice. */
    void sell(HoldId hold) {
        var places = holds.sell(hold);
        if (!places.numbered()) {
            inventory.sell(places.section(), places.quantity());
        }
    }

    /** In the order that the buyer saw, which is the one of the attendees. Empty in general admission. */
    List<Seat> seatsOf(OrderInProcess order) {
        return holds.find(order.hold(), order.buyer()).orElseThrow().hold().seats();
    }

    void giveBackLocked(HoldId hold) {
        returnPlaces.giveBack(List.of(holds.releaseLocked(hold)));
    }

    void giveBackSold(HoldId hold) {
        returnPlaces.giveBackSold(holds.releaseSold(hold));
    }
}
