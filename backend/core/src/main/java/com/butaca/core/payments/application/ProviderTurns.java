package com.butaca.core.payments.application;

import java.util.concurrent.Semaphore;
import org.springframework.stereotype.Component;

/**
 * Limits the calls to the provider at once. The turn comes before the attempt is saved: otherwise the
 * request could wait here while its time runs, and leave after it was taken as not processed.
 */
@Component
class ProviderTurns {

    private final Semaphore turns;

    ProviderTurns(PaymentsProperties properties) {
        this.turns = new Semaphore(properties.maxConcurrentCalls(), true);
    }

    void take() {
        turns.acquireUninterruptibly();
    }

    void giveBack() {
        turns.release();
    }
}
