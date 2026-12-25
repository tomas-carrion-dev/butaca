package com.butaca.core.booking;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

/** Runs tasks in parallel, all released at once by a barrier. */
public final class Race {

    private static final int LIMIT_IN_SECONDS = 30;

    private Race() {}

    /** The results, in the order of the tasks. Fails if any of them throws. */
    public static <T> List<T> run(List<Callable<T>> tasks) throws Exception {
        var start = new CyclicBarrier(tasks.size());
        try (var threads = Executors.newFixedThreadPool(tasks.size())) {
            List<Future<T>> running = tasks.stream()
                    .map(task -> threads.submit(() -> {
                        start.await(LIMIT_IN_SECONDS, TimeUnit.SECONDS);
                        return task.call();
                    }))
                    .toList();
            List<T> results = new ArrayList<>();
            for (Future<T> result : running) {
                results.add(result.get(LIMIT_IN_SECONDS, TimeUnit.SECONDS));
            }
            return results;
        }
    }

    public static <T> List<T> run(int threads, Callable<T> task) throws Exception {
        return run(IntStream.range(0, threads).mapToObj(_ -> task).toList());
    }
}
