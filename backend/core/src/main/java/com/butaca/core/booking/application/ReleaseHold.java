package com.butaca.core.booking.application;

import com.butaca.core.booking.domain.HoldId;
import com.butaca.shared.BuyerId;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Returns the places of a hold that the buyer no longer wants. */
@Service
public class ReleaseHold {

    private final SeatHolds holds;
    private final ReturnPlaces returnPlaces;

    ReleaseHold(SeatHolds holds, ReturnPlaces returnPlaces) {
        this.holds = holds;
        this.returnPlaces = returnPlaces;
    }

    /** False if the buyer has no such hold. True also when it was already released or expired. */
    @Transactional
    public boolean release(HoldId id, BuyerId buyer) {
        var released = holds.release(id, buyer);
        released.ifPresent(places -> returnPlaces.giveBack(List.of(places)));
        return released.isPresent() || holds.find(id, buyer).isPresent();
    }
}
