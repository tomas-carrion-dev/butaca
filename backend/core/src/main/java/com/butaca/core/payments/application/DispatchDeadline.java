package com.butaca.core.payments.application;

import java.time.Clock;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

/**
 * Until when a saved request can leave. After a pause, the reconciliation may already have taken it as
 * not processed. It compares two readings of this clock, never one with the clock of the database.
 */
@Component
class DispatchDeadline {

    private final Clock clock;
    private final PaymentsProperties properties;

    DispatchDeadline(@Qualifier("paymentsClock") Clock clock, PaymentsProperties properties) {
        this.clock = clock;
        this.properties = properties;
    }

    Instant fromNow() {
        return clock.instant().plus(properties.dispatchMargin());
    }

    boolean isOver(Instant deadline) {
        return clock.instant().isAfter(deadline);
    }
}
