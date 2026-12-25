package com.butaca.core.booking.application;

import com.butaca.core.booking.application.Inventory.SectionReading;
import com.butaca.core.booking.application.PlaceHoldResult.KeyReused;
import com.butaca.core.booking.application.PlaceHoldResult.NotEnoughStock;
import com.butaca.core.booking.application.PlaceHoldResult.NotOnSaleYet;
import com.butaca.core.booking.application.PlaceHoldResult.Placed;
import com.butaca.core.booking.application.PlaceHoldResult.QuantityInNumberedSection;
import com.butaca.core.booking.application.PlaceHoldResult.RequestInProgress;
import com.butaca.core.booking.application.PlaceHoldResult.SalesClosed;
import com.butaca.core.booking.application.PlaceHoldResult.SeatsInGeneralAdmission;
import com.butaca.core.booking.application.PlaceHoldResult.SeatsNotSupported;
import com.butaca.core.booking.application.PlaceHoldResult.UnknownSection;
import com.butaca.core.booking.application.SeatHolds.Insertion.Inserted;
import com.butaca.core.booking.application.SeatHolds.Insertion.KeyInProgress;
import com.butaca.core.booking.application.SeatHolds.Insertion.KeyTaken;
import com.butaca.core.booking.application.SeatHolds.NewHold;
import com.butaca.core.booking.domain.RequestedPlaces;
import com.butaca.core.booking.domain.RequestedPlaces.Quantity;
import com.butaca.core.booking.domain.RequestedPlaces.Seats;
import com.butaca.core.booking.domain.SellableSection;
import com.butaca.shared.BuyerId;
import com.butaca.shared.SectionId;
import com.butaca.shared.ShowId;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

/** Holds places for a buyer. The same request with the same key always gets the same hold. */
@Service
public class PlaceHold {

    private final SeatHolds holds;
    private final Inventory inventory;
    private final TransactionOperations transaction;
    private final BookingProperties properties;

    PlaceHold(SeatHolds holds, Inventory inventory, TransactionOperations transaction, BookingProperties properties) {
        this.holds = holds;
        this.inventory = inventory;
        this.transaction = transaction;
        this.properties = properties;
    }

    public record Request(BuyerId buyer, UUID idempotencyKey, ShowId show, SectionId section, RequestedPlaces places) {}

    /** A rejection leaves nothing behind, so the same request can be sent again with its key. */
    public PlaceHoldResult place(Request request) {
        return transaction.execute(status -> {
            PlaceHoldResult result = earlierHold(request).orElseGet(() -> newHold(request));
            if (!(result instanceof Placed)) {
                status.setRollbackOnly();
            }
            return result;
        });
    }

    private Optional<PlaceHoldResult> earlierHold(Request request) {
        return holds.findByKey(request.buyer(), request.idempotencyKey())
                .map(reading -> reading.hold().isFor(request.show(), request.section(), request.places())
                        ? new Placed(reading)
                        : new KeyReused());
    }

    private PlaceHoldResult newHold(Request request) {
        return inventory
                .find(request.show(), request.section())
                .map(reading -> holdIn(reading, request))
                .orElseGet(UnknownSection::new);
    }

    private PlaceHoldResult holdIn(SectionReading reading, Request request) {
        boolean numbered = reading.section().numbered();
        return switch (request.places()) {
            case Seats _ -> numbered ? new SeatsNotSupported() : new SeatsInGeneralAdmission();
            case Quantity(int quantity) ->
                numbered ? new QuantityInNumberedSection() : holdIfOnSale(reading, request, quantity);
        };
    }

    private PlaceHoldResult holdIfOnSale(SectionReading reading, Request request, int quantity) {
        var window = reading.section().salesWindow();
        return switch (window.stateAt(reading.readAt())) {
            case NOT_OPEN_YET -> new NotOnSaleYet(window.salesOpenAt());
            case CLOSED -> new SalesClosed();
            case OPEN -> insert(reading.section(), request, quantity);
        };
    }

    private PlaceHoldResult insert(SellableSection section, Request request, int quantity) {
        var hold = new NewHold(
                request.buyer(),
                request.idempotencyKey(),
                request.show(),
                section,
                quantity,
                properties.holdDuration());
        return switch (holds.insert(hold)) {
            // Last, because every buyer of the section waits for this row until the transaction ends
            case Inserted(HoldReading reading) ->
                inventory.hold(section.id(), quantity) ? new Placed(reading) : new NotEnoughStock();
            case KeyTaken() -> earlierHold(request).orElseThrow();
            case KeyInProgress() -> new RequestInProgress();
        };
    }
}
