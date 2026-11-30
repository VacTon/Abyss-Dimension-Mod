package io.github.vacton.abyss.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * Runs database work on ONE background thread, so the server thread never waits for the disk.
 *
 * Because there is a single thread, tasks run strictly one after another in the order they were
 * submitted. That matters: DatabaseConnection holds one shared JDBC Connection, which must not be
 * used from two threads at the same time.
 */
public class AsyncRunner implements AutoCloseable {
    private static final Logger LOGGER = LoggerFactory.getLogger("abyss");
    private static final long SHUTDOWN_WAIT_SECONDS = 10;

    private final ExecutorService executor;

    public AsyncRunner(String threadName) {
        ClassLoader modLoader = AsyncRunner.class.getClassLoader();
        this.executor = Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, threadName);
            thread.setDaemon(true);
            // Same class loader as the mod, so the JDBC driver bundled with the mod can be found.
            thread.setContextClassLoader(modLoader);
            return thread;
        });
    }

    /** Run a task that returns a value. If it throws, the returned future completes exceptionally. */
    public <T> CompletableFuture<T> submit(Supplier<T> task) {
        return CompletableFuture.supplyAsync(task, executor);
    }

    /** Run a task that returns nothing. */
    public CompletableFuture<Void> submit(Runnable task) {
        return CompletableFuture.runAsync(task, executor);
    }

    /** Finish the queued tasks, then stop the thread. Waits a few seconds at most. */
    @Override
    public void close() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(SHUTDOWN_WAIT_SECONDS, TimeUnit.SECONDS)) {
                LOGGER.warn("Database thread did not finish in {} s, forcing stop", SHUTDOWN_WAIT_SECONDS);
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
