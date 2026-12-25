package com.butaca.core.booking.application;

import com.butaca.core.booking.application.Orders.EarlierOrder;
import com.butaca.core.booking.application.SeatHolds.Locking.LockInProgress;
import com.butaca.core.booking.application.SeatHolds.Locking.Locked;
import com.butaca.core.booking.application.SeatHolds.Locking.NotLocked;
import com.butaca.core.booking.application.StartOrderResult.HoldExpired;
import com.butaca.core.booking.application.StartOrderResult.HoldNotActive;
import com.butaca.core.booking.application.StartOrderResult.KeyReused;
import com.butaca.core.booking.application.StartOrderResult.RequestInProgress;
import com.butaca.core.booking.application.StartOrderResult.Started;
import com.butaca.core.booking.application.StartOrderResult.UnknownHold;
import com.butaca.core.booking.application.StartOrderResult.WrongNumberOfAttendees;
import com.butaca.core.booking.domain.HoldId;
import com.butaca.core.booking.domain.HoldStatus;
import com.butaca.shared.BuyerId;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

/** Pays a hold. The same request with the same key always gets the same order. */
@Service
public class StartOrder {

    private final Orders orders;
    private final SeatHolds holds;
    private final TransactionOperations transaction;
    private final CreateOrder createOrder;

    StartOrder(Orders orders, SeatHolds holds, TransactionOperations transaction, CreateOrder createOrder) {
        this.orders = orders;
        this.holds = holds;
        this.transaction = transaction;
        this.createOrder = createOrder;
    }

    /** @param attendees one for each place, in the order of the seats of the hold */
    public record Request(
            BuyerId buyer, UUID idempotencyKey, HoldId hold, List<String> attendees, String paymentToken) {

        public Request {
            attendees = List.copyOf(attendees);
        }

        /** The answer when this key already has an order. */
        StartOrderResult answerFrom(EarlierOrder earlier) {
            return earlier.requestHash().equals(hash()) ? new Started(earlier.order()) : new KeyReused();
        }

        /** Recognises a repeated request without saving the payment token. */
        String hash() {
            var digest = sha256();
            add(digest, hold.value().toString());
            attendees.forEach(name -> add(digest, name));
            add(digest, paymentToken);
            return HexFormat.of().formatHex(digest.digest());
        }

        /** The length goes first. Otherwise "ab" and "c" would give the same hash as "a" and "bc". */
        private static void add(MessageDigest digest, String part) {
            byte[] bytes = part.getBytes(StandardCharsets.UTF_8);
            digest.update(
                    ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
            digest.update(bytes);
        }

        private static MessageDigest sha256() {
            try {
                return MessageDigest.getInstance("SHA-256");
            } catch (NoSuchAlgorithmException e) {
                throw new IllegalStateException("Every Java platform has SHA-256", e);
            }
        }

        /** Leaves out the names and the token, because they are never logged. */
        @Override
        public String toString() {
            return "Request[buyer=%s, hold=%s]".formatted(buyer, hold);
        }
    }

    /** A rejection leaves nothing behind, not even the lock of the hold, so the request can be sent again. */
    public StartOrderResult start(Request request) {
        return transaction.execute(status -> {
            StartOrderResult result = earlierOrder(request).orElseGet(() -> lockAndCreate(request));
            if (!(result instanceof Started)) {
                status.setRollbackOnly();
            }
            return result;
        });
    }

    private Optional<StartOrderResult> earlierOrder(Request request) {
        return orders.findByKey(request.buyer(), request.idempotencyKey()).map(request::answerFrom);
    }

    private StartOrderResult lockAndCreate(Request request) {
        return switch (holds.lock(request.hold(), request.buyer())) {
            case Locked(var places)
            when places.quantity() != request.attendees().size() -> new WrongNumberOfAttendees(places.quantity());
            case Locked _ -> createOrder.create(request);
            // The same request may have locked the hold while this one waited for it
            case NotLocked() -> earlierOrder(request).orElseGet(() -> whyNotLocked(request));
            case LockInProgress() -> new RequestInProgress();
        };
    }

    private StartOrderResult whyNotLocked(Request request) {
        return holds.find(request.hold(), request.buyer())
                .<StartOrderResult>map(
                        reading -> reading.status() == HoldStatus.EXPIRED ? new HoldExpired() : new HoldNotActive())
                .orElseGet(UnknownHold::new);
    }
}
