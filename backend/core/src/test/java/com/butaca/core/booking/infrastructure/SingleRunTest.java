package com.butaca.core.booking.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class SingleRunTest {

    private final SingleRun singleRun = new SingleRun();
    private final AtomicInteger runs = new AtomicInteger();

    @Test
    void doesNotStartWhileTheRunBeforeGoesOn() {
        singleRun.run(() -> {
            runs.incrementAndGet();
            singleRun.run(runs::incrementAndGet);
        });
        assertThat(runs).hasValue(1);

        singleRun.run(runs::incrementAndGet);
        assertThat(runs).hasValue(2);
    }

    @Test
    void runsAgainAfterAFailure() {
        assertThatIllegalStateException()
                .isThrownBy(() -> singleRun.run(() -> {
                    throw new IllegalStateException("Fails on purpose");
                }));

        singleRun.run(runs::incrementAndGet);
        assertThat(runs).hasValue(1);
    }
}
