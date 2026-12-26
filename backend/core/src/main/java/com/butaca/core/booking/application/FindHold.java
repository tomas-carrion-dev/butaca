package com.butaca.core.booking.application;

import com.butaca.core.booking.domain.HoldId;
import com.butaca.shared.BuyerId;
import java.util.Optional;
import org.springframework.stereotype.Service;

/** Shows a buyer one of their holds. */
@Service
public class FindHold {

    private final SeatHolds holds;

    FindHold(SeatHolds holds) {
        this.holds = holds;
    }

    /** Empty also when the hold belongs to another buyer. */
    public Optional<HoldReading> find(HoldId id, BuyerId buyer) {
        return holds.find(id, buyer);
    }
}
