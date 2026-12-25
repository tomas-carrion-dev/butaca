package com.butaca.core.payments.infrastructure;

import com.butaca.core.payments.application.ReconcileAttempts;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * At a fixed rate, because Spring runs every fixed-delay job in one thread: a slow provider would stop
 * the expiry of the holds. Two runs at once are safe, and share the attempts.
 */
@Component
class ReconciliationJob {

    private final ReconcileAttempts reconcileAttempts;

    ReconciliationJob(ReconcileAttempts reconcileAttempts) {
        this.reconcileAttempts = reconcileAttempts;
    }

    @Scheduled(
            initialDelayString = "${butaca.payments.reconciliation-interval}",
            fixedRateString = "${butaca.payments.reconciliation-interval}")
    void run() {
        reconcileAttempts.reconcile();
    }
}
