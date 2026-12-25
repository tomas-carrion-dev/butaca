package com.butaca.core.payments;

import com.butaca.core.payments.application.PaymentProvider;
import com.butaca.core.payments.application.ProviderRequest;
import com.butaca.core.payments.domain.Operation;
import com.butaca.core.payments.domain.ProviderAnswer;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Goes between Payments and the client of the provider: it counts the calls and can stop the process. */
final class ProviderProbe implements PaymentProvider {

    private final PaymentProvider provider;
    private final List<Call> calls = new CopyOnWriteArrayList<>();
    private final AtomicInteger running = new AtomicInteger();
    private final AtomicInteger mostAtOnce = new AtomicInteger();
    private final AtomicReference<@Nullable Operation> stopAfter = new AtomicReference<>();

    ProviderProbe(PaymentProvider provider) {
        this.provider = provider;
    }

    /** @param sent null if it only asked what happened */
    record Call(UUID key, @Nullable Operation sent, boolean insideTransaction) {}

    /** An error and not an exception, because nothing in the application handles it. */
    static final class ProcessStopped extends Error {

        ProcessStopped() {
            super("Stopped on purpose, before the answer is saved");
        }
    }

    void reset() {
        calls.clear();
        mostAtOnce.set(0);
        stopAfter.set(null);
    }

    /** Only once. */
    void stopAfter(Operation operation) {
        stopAfter.set(operation);
    }

    boolean hasStopped() {
        return stopAfter.get() == null;
    }

    List<Call> calls() {
        return calls;
    }

    int mostAtOnce() {
        return mostAtOnce.get();
    }

    @Override
    public ProviderAnswer send(ProviderRequest request) {
        enter(new Call(request.key(), request.operation(), isInsideTransaction()));
        try {
            var answer = provider.send(request);
            if (stopAfter.compareAndSet(request.operation(), null)) {
                throw new ProcessStopped();
            }
            return answer;
        } finally {
            running.decrementAndGet();
        }
    }

    @Override
    public Optional<ProviderAnswer> find(UUID key) {
        enter(new Call(key, null, isInsideTransaction()));
        try {
            return provider.find(key);
        } finally {
            running.decrementAndGet();
        }
    }

    private void enter(Call call) {
        calls.add(call);
        int now = running.incrementAndGet();
        mostAtOnce.accumulateAndGet(now, Math::max);
    }

    private static boolean isInsideTransaction() {
        return TransactionSynchronizationManager.isActualTransactionActive();
    }
}
