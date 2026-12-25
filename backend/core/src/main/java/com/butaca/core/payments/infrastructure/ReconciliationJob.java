package com.butaca.core.payments.infrastructure;

import com.butaca.core.payments.application.ReconcileAttempts;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * At a fixed rate, because Spring runs every fixed-delay job in one thread: a slow provider would stop
 * the expiry of the holds. Then Spring no longer waits for the run before, so this class does. Several
 * instances of the application can run at once.
 */
@Component
class ReconciliationJob {

    private final ReconcileAttempts reconcileAttempts;
    private final AtomicBoolean running = new AtomicBoolean();

    ReconciliationJob(ReconcileAttempts reconcileAttempts) {
        this.reconcileAttempts = reconcileAttempts;
    }

    @Scheduled(
            initialDelayString = "${butaca.payments.reconciliation-interval}",
            fixedRateString = "${butaca.payments.reconciliation-interval}")
    void run() {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        try {
            reconcileAttempts.reconcile();
        } finally {
            running.set(false);
        }
    }
}
