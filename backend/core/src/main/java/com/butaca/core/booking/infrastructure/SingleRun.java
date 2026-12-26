package com.butaca.core.booking.infrastructure;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Skips a run while the one before goes on. A job at a fixed rate needs it, because Spring does not wait.
 * At a fixed delay Spring waits, but it runs all those jobs in one thread, and a slow one stops the rest.
 */
final class SingleRun {

    private final AtomicBoolean running = new AtomicBoolean();

    void run(Runnable task) {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        try {
            task.run();
        } finally {
            running.set(false);
        }
    }
}
