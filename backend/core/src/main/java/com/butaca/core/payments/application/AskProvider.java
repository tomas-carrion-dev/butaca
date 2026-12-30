package com.butaca.core.payments.application;

import com.butaca.core.payments.application.DueAttempt.Lookup;
import com.butaca.core.payments.application.DueAttempt.Repetition;
import com.butaca.core.payments.domain.Operation;
import com.butaca.core.payments.domain.ProviderAnswer;
import com.butaca.core.payments.domain.ProviderAnswer.NotProcessed;
import com.butaca.core.payments.domain.ProviderAnswer.NotSent;
import com.butaca.core.payments.domain.ProviderAnswer.Unknown;
import java.time.Instant;
import java.util.Optional;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Saves, calls and saves again. The call is never inside a transaction. If the process stops between
 * two steps, the saved attempt is resolved by {@link ReconcileAttempts}.
 */
@Component
class AskProvider {

    private static final Logger LOG = LoggerFactory.getLogger(AskProvider.class);

    private final PaymentProvider provider;
    private final RecordAnswer recordAnswer;
    private final TransactionOperations transaction;
    private final DispatchDeadline deadline;

    /** An attempt that is already in the database, and until when its request can leave. */
    record SavedRequest(ProviderRequest request, Instant sendBefore) {}

    AskProvider(
            PaymentProvider provider,
            RecordAnswer recordAnswer,
            TransactionOperations transaction,
            DispatchDeadline deadline) {
        this.provider = provider;
        this.recordAnswer = recordAnswer;
        this.transaction = transaction;
        this.deadline = deadline;
    }

    /**
     * Calls, saves the answer, and does the same with what follows from it. A failure is only reported, because
     * the attempt is saved and {@link ReconcileAttempts} ends it.
     */
    void ask(SavedRequest saved) {
        var next = Optional.of(saved);
        while (next.isPresent()) {
            next = askOnce(next.get());
        }
    }

    private Optional<SavedRequest> askOnce(SavedRequest saved) {
        var request = saved.request();
        try {
            var answer = send(saved);
            return save(() -> recordAnswer.record(request.key(), request.operation(), answer));
        } catch (RuntimeException e) {
            // Without the text of the exception, which could have a part of the request, such as the token
            LOG.warn(
                    "Attempt {} did not end: {}. The reconciliation will end it",
                    request.key(),
                    e.getClass().getName());
            return Optional.empty();
        }
    }

    void check(DueAttempt attempt) {
        switch (attempt) {
            case Lookup(var key, var arrivalOver) -> {
                var answer = provider.find(key).orElseGet(() -> arrivalOver ? new NotProcessed() : new Unknown());
                save(() -> recordAnswer.record(key, Operation.AUTHORIZE, answer))
                        .ifPresent(this::ask);
            }
            case Repetition(var request) -> {
                var answer = provider.send(request);
                save(() -> recordAnswer.record(request.key(), request.operation(), answer))
                        .ifPresent(this::ask);
            }
        }
    }

    /** @param step saves the attempt in the database and returns its request, if there is one */
    Optional<SavedRequest> save(Supplier<Optional<ProviderRequest>> step) {
        return transaction.execute(_ -> {
            // Before the first statement, so it never starts later than the time of the attempt in the database
            var sendBefore = deadline.fromNow();
            return step.get().map(request -> new SavedRequest(request, sendBefore));
        });
    }

    private ProviderAnswer send(SavedRequest saved) {
        return deadline.isOver(saved.sendBefore()) ? new NotSent() : provider.send(saved.request());
    }
}
