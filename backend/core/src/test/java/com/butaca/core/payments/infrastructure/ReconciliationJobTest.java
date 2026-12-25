package com.butaca.core.payments.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

import com.butaca.core.payments.application.ReconcileAttempts;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(10)
class ReconciliationJobTest {

    private final ReconcileAttempts reconcileAttempts = mock();
    private final ReconciliationJob job = new ReconciliationJob(reconcileAttempts);
    private final AtomicInteger runs = new AtomicInteger();

    /** With a slow provider, a run can take longer than the interval. They must not pile up. */
    @Test
    void doesNotStartWhileTheRunBeforeGoesOn() throws Exception {
        var started = new CountDownLatch(1);
        var end = new CountDownLatch(1);
        doAnswer(_ -> {
                    if (runs.incrementAndGet() == 1) {
                        started.countDown();
                        end.await();
                    }
                    return null;
                })
                .when(reconcileAttempts)
                .reconcile();

        try (var threads = Executors.newVirtualThreadPerTaskExecutor()) {
            var slow = threads.submit(job::run);
            started.await();
            job.run();
            int runsMeanwhile = runs.get();
            end.countDown();
            slow.get(5, TimeUnit.SECONDS);
            assertThat(runsMeanwhile).isOne();
        }
        job.run();
        assertThat(runs).hasValue(2);
    }

    @Test
    void runsAgainAfterAFailure() {
        doAnswer(_ -> {
                    if (runs.incrementAndGet() == 1) {
                        throw new IllegalStateException("Fails on purpose");
                    }
                    return null;
                })
                .when(reconcileAttempts)
                .reconcile();

        assertThatIllegalStateException().isThrownBy(job::run);
        job.run();

        assertThat(runs).hasValue(2);
    }
}
