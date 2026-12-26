package com.butaca.core.booking.application;

import com.butaca.core.booking.domain.HoldId;
import com.butaca.shared.BuyerId;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Returns the places of a hold that the buyer no longer wants. */
@Service
public class ReleaseHold {

    public enum Outcome {
        /** Now or before. Also when it expired. */
        RELEASED,
        /** It is being paid or already sold, so only its order can return the places. */
        IN_AN_ORDER,
        /** The buyer has no such hold. */
        UNKNOWN
    }

    private final SeatHolds holds;
    private final ReturnPlaces returnPlaces;

    ReleaseHold(SeatHolds holds, ReturnPlaces returnPlaces) {
        this.holds = holds;
        this.returnPlaces = returnPlaces;
    }

    @Transactional
    public Outcome release(HoldId id, BuyerId buyer) {
        var released = holds.release(id, buyer);
        released.ifPresent(places -> returnPlaces.giveBack(List.of(places)));
        return released.isPresent()
                ? Outcome.RELEASED
                : holds.find(id, buyer).map(ReleaseHold::whyNot).orElse(Outcome.UNKNOWN);
    }

    private static Outcome whyNot(HoldReading reading) {
        return switch (reading.status()) {
            case LOCKED, SOLD -> Outcome.IN_AN_ORDER;
            case ACTIVE, EXPIRED, RELEASED -> Outcome.RELEASED;
        };
    }
}
