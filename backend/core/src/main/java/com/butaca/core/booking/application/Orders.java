package com.butaca.core.booking.application;

import com.butaca.core.booking.domain.HoldId;
import com.butaca.core.booking.domain.OrderMessage;
import com.butaca.core.booking.domain.OrderState;
import com.butaca.shared.BuyerId;
import com.butaca.shared.OrderId;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Port: the saved orders. */
public interface Orders {

    Optional<EarlierOrder> findByKey(BuyerId buyer, UUID idempotencyKey);

    /** Empty also when the order belongs to another buyer. */
    Optional<OrderReading> find(OrderId id, BuyerId buyer);

    /**
     * Newest first.
     *
     * @param after the last order of the page before. Null for the first page
     */
    List<OrderReading> findOf(BuyerId buyer, @Nullable OrderId after, int limit);

    /** Saves the order with its attendees. */
    Insertion insert(NewOrder order);

    /** Empty if the order does not exist. */
    Optional<OrderInProcess> findInProcess(OrderId id);

    /** False, without any change, if the message was already saved. */
    boolean saveMessage(ReceivedMessage message);

    /** The message changed its order. */
    void markApplied(ReceivedMessage message);

    /** False, without any change, if another message moved the order first. */
    boolean move(OrderInProcess order, OrderState next);

    /** Still without its seats, which belong to the hold. */
    PaidOrder findPaid(OrderId id);

    /** @param requestHash of the request that created the order */
    record EarlierOrder(OrderReading order, String requestHash) {}

    record NewOrder(
            BuyerId buyer,
            UUID idempotencyKey,
            HoldId hold,
            String requestHash,
            List<String> attendees,
            Duration deadline) {

        public NewOrder {
            attendees = List.copyOf(attendees);
        }

        /** Leaves the names out, because personal data is never logged. */
        @Override
        public String toString() {
            return "NewOrder[hold=%s]".formatted(hold);
        }
    }

    /**
     * @param id the same when the message is delivered again
     * @param correlationId only for the log. The order has its own
     */
    record ReceivedMessage(UUID id, OrderId order, OrderMessage type, UUID correlationId) {}

    sealed interface Insertion {

        record Inserted(OrderReading order, UUID correlationId) implements Insertion {}

        /** Another request with this key finished first. */
        record KeyTaken(EarlierOrder earlier) implements Insertion {}

        /** Another request with this key has not finished. The transaction can only be rolled back. */
        record KeyInProgress() implements Insertion {}
    }
}
