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

    /** Only an active hold whose time is not over. From then on its order decides, so it never expires. */
    Locking lock(HoldId id, BuyerId buyer);

    /** Fails if the hold is not locked. */
    HeldPlaces sell(HoldId id);

    /** Ends the hold of a cancelled order. Fails if it is not locked. */
    HeldPlaces releaseLocked(HoldId id);

    /** Ends the hold of a refunded order. Fails if it is not sold. */
    HeldPlaces releaseSold(HoldId id);

    /** Marks up to {@code limit} holds whose time is over. Skips the ones that someone else is changing. */
    List<HeldPlaces> expire(int limit);

    record NewHold(
            BuyerId buyer,
            UUID idempotencyKey,
            ShowId show,
            SellableSection section,
            int quantity,
            Duration duration) {}

    /** What a hold takes from the inventory and from the allowance of its buyer. */
    record HeldPlaces(HoldId hold, BuyerId buyer, ShowId show, SectionId section, boolean numbered, int quantity) {}

    sealed interface Locking {

        record Locked(HeldPlaces places) implements Locking {}

        /** Unknown, foreign, over or already in use. Another request may have locked it just before. */
        record NotLocked() implements Locking {}

        /** Someone else is changing the hold. The transaction can only be rolled back. */
        record LockInProgress() implements Locking {}
    }

    sealed interface Insertion {

        record Inserted(HoldReading reading) implements Insertion {}

        /** Another request with this key finished first. */
        record KeyTaken() implements Insertion {}

        /** Another request with this key has not finished. The transaction can only be rolled back. */
        record KeyInProgress() implements Insertion {}
    }
}
