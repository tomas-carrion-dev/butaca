package com.butaca.core.booking.application;

import com.butaca.core.booking.domain.HoldId;
import com.butaca.core.booking.domain.SellableSection;
import com.butaca.shared.BuyerId;
import com.butaca.shared.SectionId;
import com.butaca.shared.ShowId;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Port: the saved holds. */
public interface SeatHolds {

    Optional<HoldReading> findByKey(BuyerId buyer, UUID idempotencyKey);

    /** Empty also when the hold belongs to another buyer. */
    Optional<HoldReading> find(HoldId id, BuyerId buyer);

    Insertion insert(NewHold hold);

    /** Empty if the buyer has no active hold with this id. */
    Optional<HeldPlaces> release(HoldId id, BuyerId buyer);

    /** Marks up to {@code limit} holds whose time is over. Skips the ones that someone else is changing. */
    List<HeldPlaces> expire(int limit);

    record NewHold(
            BuyerId buyer,
            UUID idempotencyKey,
            ShowId show,
            SellableSection section,
            int quantity,
            Duration duration) {}

    /** Places that a hold no longer needs. */
    record HeldPlaces(HoldId hold, BuyerId buyer, ShowId show, SectionId section, boolean numbered, int quantity) {}

    sealed interface Insertion {

        record Inserted(HoldReading reading) implements Insertion {}

        /** Another request with this key finished first. */
        record KeyTaken() implements Insertion {}

        /** Another request with this key has not finished. The transaction can only be rolled back. */
        record KeyInProgress() implements Insertion {}
    }
}
