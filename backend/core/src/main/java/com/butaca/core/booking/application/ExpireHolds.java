package com.butaca.core.booking.application;

import static java.util.Comparator.comparing;
import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.summingInt;

import com.butaca.core.booking.application.SeatHolds.HeldPlaces;
import com.butaca.shared.SectionId;
import java.util.List;
import java.util.TreeMap;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

/** Returns the places of the holds whose time is over. Several instances can run at once. */
@Service
public class ExpireHolds {

    private final SeatHolds holds;
    private final Inventory inventory;
    private final TransactionOperations transaction;
    private final BookingProperties properties;

    ExpireHolds(SeatHolds holds, Inventory inventory, TransactionOperations transaction, BookingProperties properties) {
        this.holds = holds;
        this.inventory = inventory;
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
        // Always in the order of the section id. Two jobs that lock the same sections in a different
        // order wait for each other, and PostgreSQL ends one of them with a deadlock error
        var placesBySection = expired.stream()
                .collect(groupingBy(
                        HeldPlaces::section,
                        () -> new TreeMap<>(comparing(SectionId::value)),
                        summingInt(HeldPlaces::quantity)));
        placesBySection.forEach(inventory::giveBack);
        return expired.size();
    }
}
