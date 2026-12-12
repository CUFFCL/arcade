package com.cuffcl.arcade.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class TaskSchedulerTest {

    @Test
    void laterRunsOnceAtTheRightTick() {
        TaskScheduler s = new TaskScheduler();
        List<Long> runs = new ArrayList<>();
        s.later(3, () -> runs.add(s.now()));
        for (int i = 0; i < 10; i++) {
            s.tick();
        }
        assertEquals(List.of(3L), runs);
        assertEquals(0, s.activeCount());
    }

    @Test
    void repeatRunsUntilCancelled() {
        TaskScheduler s = new TaskScheduler();
        int[] count = {0};
        TaskScheduler.Handle h = s.repeat(0, 2, () -> count[0]++);
        for (int i = 0; i < 10; i++) {
            s.tick();
        }
        assertEquals(5, count[0]);
        h.cancel();
        for (int i = 0; i < 10; i++) {
            s.tick();
        }
        assertEquals(5, count[0]);
    }

    @Test
    void failingTaskIsReportedAndCancelledWithoutStoppingOthers() {
        TaskScheduler s = new TaskScheduler();
        List<RuntimeException> errors = new ArrayList<>();
        s.errorHandler(errors::add);
        int[] ok = {0};
        s.repeat(0, 1, () -> {
            throw new IllegalStateException("boom");
        });
        s.repeat(0, 1, () -> ok[0]++);
        for (int i = 0; i < 5; i++) {
            s.tick();
        }
        assertEquals(1, errors.size());
        assertEquals(5, ok[0]);
    }

    @Test
    void closeCancelsEverythingAndRejectsNewWork() {
        TaskScheduler s = new TaskScheduler();
        int[] count = {0};
        s.repeat(0, 1, () -> count[0]++);
        s.close();
        TaskScheduler.Handle late = s.later(0, () -> count[0]++);
        for (int i = 0; i < 5; i++) {
            s.tick();
        }
        assertEquals(0, count[0]);
        assertTrue(late.isCancelled());
        assertEquals(0, s.activeCount());
    }
}
