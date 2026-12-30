package com.butaca.core.payments.application;

import com.butaca.core.payments.application.AskProvider.SavedRequest;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

/**
 * Saves an attempt and returns, while another thread calls the provider. Commands arrive one at a time, so
 * waiting for a slow payment would stop the ones of other orders.
 */
@Component
class CallInTurn {

    private static final Logger LOG = LoggerFactory.getLogger(CallInTurn.class);

    private final AskProvider askProvider;
    private final ProviderTurns turns;
    private final Executor calls;

    CallInTurn(AskProvider askProvider, ProviderTurns turns, @Qualifier("applicationTaskExecutor") Executor calls) {
        this.askProvider = askProvider;
        this.turns = turns;
        this.calls = calls;
    }

    /**
     * Waits for a turn before it saves. A failure to save goes up, so the command is delivered again. After that,
     * a failure is only reported, because the attempt is saved and {@link ReconcileAttempts} ends it.
     *
     * @param decision saves the attempt in the database and returns its request, if there is one
     */
    void saveAndCall(Supplier<Optional<ProviderRequest>> decision) {
        turns.take();
        boolean handedOver = false;
        try {
            var saved = askProvider.save(decision);
            handedOver = saved.isPresent() && handOver(saved.get());
        } finally {
            if (!handedOver) {
                turns.giveBack();
            }
        }
    }

    /** False if no thread took it, as when the application stops. */
    private boolean handOver(SavedRequest saved) {
        try {
            calls.execute(() -> callAndGiveBack(saved));
            return true;
        } catch (RejectedExecutionException e) {
            report(saved, e);
            return false;
        }
    }

    private void callAndGiveBack(SavedRequest saved) {
        try {
            askProvider.ask(saved);
        } catch (RuntimeException e) {
            report(saved, e);
        } finally {
            turns.giveBack();
        }
    }

    /** Without the text of the exception, which could have a part of the request, such as the token. */
    private static void report(SavedRequest saved, RuntimeException e) {
        LOG.warn(
                "Attempt {} did not end: {}. The reconciliation will end it",
                saved.request().key(),
                e.getClass().getName());
    }
}
