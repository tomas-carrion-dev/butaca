package com.butaca.core.payments.application;

import java.util.Optional;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Resolves the attempts that ended without a definite answer, also those of a process that stopped.
 * Several instances can run at once.
 */
@Service
public class ReconcileAttempts {

    private static final Logger LOG = LoggerFactory.getLogger(ReconcileAttempts.class);

    private final Payments payments;
    private final AskProvider askProvider;
    private final ProviderTurns turns;
    private final TransactionOperations transaction;

    ReconcileAttempts(
            Payments payments, AskProvider askProvider, ProviderTurns turns, TransactionOperations transaction) {
        this.payments = payments;
        this.askProvider = askProvider;
        this.turns = turns;
        this.transaction = transaction;
    }

    /** Checks every attempt that is due and waits for all of them. The turns limit how many go at once. */
    public void reconcile() {
        try (var threads = Executors.newVirtualThreadPerTaskExecutor()) {
            Optional<DueAttempt> due;
            do {
                due = takeOneWithItsTurn();
                due.ifPresent(attempt -> threads.execute(() -> check(attempt)));
            } while (due.isPresent());
        }
    }

    private Optional<DueAttempt> takeOneWithItsTurn() {
        turns.take();
        Optional<DueAttempt> due = Optional.empty();
        try {
            due = transaction.execute(_ -> payments.takeDueAttempt());
            return due;
        } finally {
            if (due.isEmpty()) {
                turns.giveBack();
            }
        }
    }

    private void check(DueAttempt attempt) {
        try {
            askProvider.check(attempt);
        } catch (RuntimeException e) {
            LOG.warn("Attempt {} could not be checked. It will be tried again", attempt.key(), e);
        } finally {
            turns.giveBack();
        }
    }
}
