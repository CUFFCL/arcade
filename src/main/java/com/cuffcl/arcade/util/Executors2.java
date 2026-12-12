package com.cuffcl.arcade.util;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Factory helpers for named background executors that never block the server thread. */
public final class Executors2 {

    private Executors2() {
    }

    public static ExecutorService singleThread(String name, Logger logger) {
        AtomicInteger counter = new AtomicInteger();
        ThreadFactory factory = runnable -> {
            Thread thread = new Thread(runnable, name + "-" + counter.incrementAndGet());
            thread.setDaemon(true);
            thread.setUncaughtExceptionHandler((t, ex) ->
                    logger.log(Level.SEVERE, "Uncaught exception on " + t.getName(), ex));
            return thread;
        };
        return Executors.newSingleThreadExecutor(factory);
    }

    /** Stops accepting work and waits for queued work to finish, up to the given time. */
    public static void shutdownGracefully(ExecutorService executor, long timeoutSeconds, Logger logger, String name) {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(timeoutSeconds, TimeUnit.SECONDS)) {
                logger.warning(name + " did not finish pending work within " + timeoutSeconds + "s");
                executor.shutdownNow();
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            executor.shutdownNow();
        }
    }
}
