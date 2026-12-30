package com.butaca.messaging;

import java.time.Duration;
import org.springframework.context.SmartLifecycle;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.scheduling.concurrent.ExecutorConfigurationSupport;

/**
 * When the service stops, waits for the messages that are being handled in other threads. Spring Boot has an
 * option to wait for them, but it does it after closing the database, so they fail anyway.
 *
 * <p>What does not finish in time is interrupted, and delivered again in the next start.
 */
final class WorkInProgress implements SmartLifecycle {

    /** Longer than the longest call to the payment provider. The time to stop in infra/compose.yaml counts it. */
    static final Duration LONGEST_WAIT = Duration.ofSeconds(10);

    /**
     * What stops first has the highest number. This goes after the consumers of Kafka, the web server and the
     * scheduled jobs, so nothing new comes in, and before the producer of Kafka.
     */
    static final int PHASE = ExecutorConfigurationSupport.DEFAULT_PHASE - 1;

    private final SimpleAsyncTaskExecutor tasks;
    private volatile boolean running;

    WorkInProgress(SimpleAsyncTaskExecutor tasks) {
        this.tasks = tasks;
    }

    @Override
    public void start() {
        running = true;
    }

    /** Waits here. The time is the one of {@link #LONGEST_WAIT}, which the executor already has. */
    @Override
    public void stop() {
        tasks.close();
        running = false;
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    @Override
    public int getPhase() {
        return PHASE;
    }

    /** A closed executor does not open again, and a context that is only paused goes on later. */
    @Override
    public boolean isPauseable() {
        return false;
    }
}
