package com.butaca.core.booking.application;

import com.butaca.core.booking.application.Inventory.SeatSelection.Held;
import com.butaca.core.booking.application.Inventory.SeatSelection.NotInSection;
import com.butaca.core.booking.application.Inventory.SeatSelection.Taken;
import com.butaca.core.booking.application.PlaceHoldResult.NotEnoughStock;
import com.butaca.core.booking.application.PlaceHoldResult.Placed;
import com.butaca.core.booking.application.PlaceHoldResult.PurchaseLimitExceeded;
import com.butaca.core.booking.application.PlaceHoldResult.RequestInProgress;
import com.butaca.core.booking.application.PlaceHoldResult.SeatsUnavailable;
import com.butaca.core.booking.application.PlaceHoldResult.UnknownSeats;
import com.butaca.core.booking.application.SeatHolds.Insertion.Inserted;
import com.butaca.core.booking.application.SeatHolds.Insertion.KeyInProgress;
import com.butaca.core.booking.application.SeatHolds.Insertion.KeyTaken;
import com.butaca.core.booking.application.SeatHolds.NewHold;
import com.butaca.core.booking.domain.RequestedPlaces.Quantity;
import com.butaca.core.booking.domain.RequestedPlaces.Seats;
import com.butaca.core.booking.domain.SellableSection;
import com.butaca.shared.SeatId;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Saves a new hold with its allowance and its places. The order of the locks is always hold,
 * allowance, inventory. The caller rolls back everything if the answer is a rejection.
 */
@Component
class ReservePlaces {

    private final SeatHolds holds;
    private final BuyerAllowances allowances;
    private final Inventory inventory;
    private final BookingProperties properties;

    ReservePlaces(SeatHolds holds, BuyerAllowances allowances, Inventory inventory, BookingProperties properties) {
        this.holds = holds;
        this.allowances = allowances;
        this.inventory = inventory;
        this.properties = properties;
    }

    PlaceHoldResult reserve(SellableSection section, PlaceHold.Request request) {
        var hold = new NewHold(
                request.buyer(),
                request.idempotencyKey(),
                request.show(),
                section,
                request.places().quantity(),
                properties.holdDuration());
        return switch (holds.insert(hold)) {
            case Inserted(HoldReading reading) -> take(reading, request);
            case KeyTaken() ->
                holds.findByKey(request.buyer(), request.idempotencyKey())
                        .map(request::answerFrom)
                        .orElseThrow();
            case KeyInProgress() -> new RequestInProgress();
        };
    }

    private PlaceHoldResult take(HoldReading reading, PlaceHold.Request request) {
        var hold = reading.hold();
        if (!allowances.take(request.buyer(), hold.showId(), hold.quantity())) {
            return new PurchaseLimitExceeded(
                    allowances.find(request.buyer(), hold.showId()).orElseThrow());
        }
        // Last, because every buyer of a general admission section waits for its row until the transaction ends
        return switch (request.places()) {
            case Quantity(int quantity) ->
                inventory.hold(hold.sectionId(), quantity) ? new Placed(reading) : new NotEnoughStock();
            case Seats(Set<SeatId> seats) -> takeSeats(reading, seats);
        };
    }

    private PlaceHoldResult takeSeats(HoldReading reading, Set<SeatId> requested) {
        var hold = reading.hold();
        return switch (inventory.holdSeats(hold.id(), hold.sectionId(), requested)) {
            case Held(var seats) -> new Placed(reading.withSeats(seats));
            case NotInSection() -> new UnknownSeats();
            case Taken(var seats) -> new SeatsUnavailable(seats);
        };
    }
}
