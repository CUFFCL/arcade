package com.cuffcl.arcade.session;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;
import java.util.function.Consumer;

/**
 * Session owned tick scheduler. Games schedule work here instead of on the Bukkit scheduler so
 * that every task is driven by the single session tick and cancelled automatically when the
 * session ends. Not thread safe; main thread only.
 */
public final class TaskScheduler {

    /** Handle to a scheduled task. */
    public static final class Handle {
        private final Runnable action;
        private final long period;
        private long due;
        private boolean cancelled;
        private final long sequence;

        private Handle(Runnable action, long due, long period, long sequence) {
            this.action = action;
            this.due = due;
            this.period = period;
            this.sequence = sequence;
        }

        public void cancel() {
            cancelled = true;
        }

        public boolean isCancelled() {
            return cancelled;
        }
    }

    private final PriorityQueue<Handle> queue = new PriorityQueue<>(
            Comparator.<Handle>comparingLong(h -> h.due).thenComparingLong(h -> h.sequence));
    private final List<Handle> dueNow = new ArrayList<>();
    private Consumer<RuntimeException> errorHandler = ex -> {
        throw ex;
    };
    private long now;
    private long sequence;
    private boolean closed;

    public void errorHandler(Consumer<RuntimeException> handler) {
        this.errorHandler = handler;
    }

    public long now() {
        return now;
    }

    /** Runs {@code action} after {@code delayTicks} ticks (0 = during the next tick). */
    public Handle later(long delayTicks, Runnable action) {
        return schedule(action, Math.max(0, delayTicks), 0);
    }

    /** Runs {@code action} every {@code periodTicks} ticks, starting after {@code delayTicks}. */
    public Handle repeat(long delayTicks, long periodTicks, Runnable action) {
        if (periodTicks <= 0) {
            throw new IllegalArgumentException("period must be positive");
        }
        return schedule(action, Math.max(0, delayTicks), periodTicks);
    }

    private Handle schedule(Runnable action, long delay, long period) {
        if (closed) {
            Handle dead = new Handle(action, now, 0, sequence++);
            dead.cancel();
            return dead;
        }
        Handle handle = new Handle(action, now + delay, period, sequence++);
        queue.add(handle);
        return handle;
    }

    /** Advances the clock by one tick and runs every task that became due. */
    public void tick() {
        now++;
        dueNow.clear();
        while (!queue.isEmpty() && queue.peek().due <= now) {
            dueNow.add(queue.poll());
        }
        for (Handle handle : dueNow) {
            if (handle.cancelled || closed) {
                continue;
            }
            try {
                handle.action.run();
            } catch (RuntimeException ex) {
                handle.cancel();
                errorHandler.accept(ex);
            }
            if (handle.period > 0 && !handle.cancelled && !closed) {
                handle.due = now + handle.period;
                queue.add(handle);
            }
        }
        dueNow.clear();
    }

    /** Number of live (not cancelled) tasks. */
    public int activeCount() {
        int count = 0;
        for (Handle h : queue) {
            if (!h.cancelled) {
                count++;
            }
        }
        return count;
    }

    public void cancelAll() {
        for (Handle h : queue) {
            h.cancel();
        }
        queue.clear();
    }

    public void close() {
        closed = true;
        cancelAll();
    }
}
