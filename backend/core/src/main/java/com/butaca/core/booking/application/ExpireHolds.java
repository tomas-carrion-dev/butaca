package com.butaca.core.booking.application;

import com.butaca.core.booking.application.SeatHolds.HeldPlaces;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

/** Returns the places of the holds whose time is over. Several instances can run at once. */
@Service
public class ExpireHolds {

    private final SeatHolds holds;
    private final ReturnPlaces returnPlaces;
    private final TransactionOperations transaction;
    private final BookingProperties properties;

    ExpireHolds(
            SeatHolds holds,
            ReturnPlaces returnPlaces,
            TransactionOperations transaction,
            BookingProperties properties) {
        this.holds = holds;
        this.returnPlaces = returnPlaces;
        this.transaction = transaction;
        this.properties = properties;
    }

    /** Works in short transactions until a batch is not full. */
    public void expire() {
        int expired;
        do {
            expired = transaction.execute(status -> expireBatch());
        } while (expired == properties.sweepBatchSize());
    }

    private int expireBatch() {
        List<HeldPlaces> expired = holds.expire(properties.sweepBatchSize());
        returnPlaces.giveBack(expired);
        return expired.size();
    }
}
