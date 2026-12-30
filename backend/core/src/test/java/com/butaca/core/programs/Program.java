package com.butaca.core.programs;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;

/** A program inside the process of the test. It can stop and start again, while others use it or go on. */
public final class Program implements AutoCloseable {

    private static final int LIMIT_IN_SECONDS = 60;

    private final Supplier<ConfigurableApplicationContext> start;
    private volatile CompletableFuture<ConfigurableApplicationContext> current;

    /** Starts it. */
    public Program(Supplier<ConfigurableApplicationContext> start) {
        this.start = start;
        this.current = CompletableFuture.completedFuture(start.get());
    }

    /** If it is stopped, waits until it starts again. */
    public ConfigurableApplicationContext application() {
        return running(current);
    }

    /**
     * Uses the program. If it stops meanwhile, nobody knows what it did, so this sends the same again to the
     * next one, as a buyer would.
     */
    public <T> T call(Function<ApplicationContext, T> use) {
        while (true) {
            var used = current;
            try {
                return use.apply(running(used));
            } catch (RuntimeException e) {
                if (used == current) {
                    throw e;
                }
            }
        }
    }

    private static ConfigurableApplicationContext running(CompletableFuture<ConfigurableApplicationContext> program) {
        return program.copy().orTimeout(LIMIT_IN_SECONDS, TimeUnit.SECONDS).join();
    }

    /** From now on, whoever calls it waits for the next one. */
    public void stop() {
        var stopping = application();
        current = new CompletableFuture<>();
        stopping.close();
    }

    /** With the same data. */
    public void startAgain() {
        startAgain(_ -> {});
    }

    /** @param prepare runs before anyone who waits can use the program */
    public void startAgain(Consumer<ApplicationContext> prepare) {
        var next = current;
        try {
            var started = start.get();
            try {
                prepare.accept(started);
                if (!next.complete(started)) {
                    throw new IllegalStateException("Only a stopped program can start again");
                }
            } catch (RuntimeException | Error e) {
                started.close();
                throw e;
            }
        } catch (RuntimeException | Error e) {
            // Then nobody waits for a program that never comes
            next.completeExceptionally(e);
            throw e;
        }
    }

    /** For good, so nobody waits for the next one. It may be stopped already. */
    @Override
    public void close() {
        current.completeExceptionally(new IllegalStateException("The program will not start again"));
        if (!current.isCompletedExceptionally()) {
            current.join().close();
        }
    }
}
