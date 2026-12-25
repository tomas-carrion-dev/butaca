package com.butaca.core.booking.infrastructure.http;

import com.butaca.core.booking.application.HoldReading;
import com.butaca.shared.Money;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * @param seats empty in a general admission section
 * @param serverTime when this was answered. A countdown compares it with {@code expiresAt}, because
 *     the clock of the buyer can be wrong
 */
record HoldDetails(
        UUID holdId,
        UUID showId,
        UUID sectionId,
        List<HeldSeat> seats,
        int quantity,
        Money unitPrice,
        Money totalPrice,
        HoldStatus status,
        Instant expiresAt,
        Instant serverTime) {

    static HoldDetails of(HoldReading reading) {
        var hold = reading.hold();
        return new HoldDetails(
                hold.id().value(),
                hold.showId().value(),
                hold.sectionId().value(),
                List.of(),
                hold.quantity(),
                hold.unitPrice(),
                hold.totalPrice(),
                switch (reading.status()) {
                    case ACTIVE -> HoldStatus.ACTIVE;
                    case EXPIRED -> HoldStatus.EXPIRED;
                    case RELEASED -> HoldStatus.RELEASED;
                },
                hold.expiresAt(),
                reading.readAt());
    }

    record HeldSeat(UUID seatId, String row, int number) {}

    enum HoldStatus {
        ACTIVE,
        LOCKED,
        SOLD,
        EXPIRED,
        RELEASED
    }
}
