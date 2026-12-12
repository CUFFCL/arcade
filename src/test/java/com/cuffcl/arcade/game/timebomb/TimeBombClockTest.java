package com.cuffcl.arcade.game.timebomb;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.game.games.timebomb.TimeBombClock;
import com.cuffcl.arcade.game.games.timebomb.TimeBombTuning;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TimeBombClockTest {

    private final TimeBombTuning t = TimeBombTuning.defaults();
    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();

    private TimeBombClock clock() {
        TimeBombClock c = new TimeBombClock(t);
        c.join(a);
        c.join(b);
        return c;
    }

    @Test
    void timersDrainAndExpire() {
        TimeBombClock c = clock();
        assertEquals(300, c.remaining(a), 1.0E-9);
        List<UUID> expired = List.of();
        int ticks = 0;
        while (expired.isEmpty()) {
            expired = c.drain(1.0, Set.of(), 1.0);
            ticks++;
        }
        assertEquals(300, ticks);
        assertEquals(2, expired.size());
    }

    @Test
    void fragmentsAddTimeUpToTheCap() {
        TimeBombClock c = clock();
        c.add(a, 60);
        assertEquals(360, c.remaining(a), 1.0E-9);
        c.add(a, 10_000);
        assertEquals(t.maxSeconds() * 20, c.remaining(a), 1.0E-9);
    }

    @Test
    void stealingIsZeroSumAndRateLimited() {
        TimeBombClock c = clock();
        double before = c.total(List.of(a, b));
        assertEquals(TimeBombClock.StealResult.STOLEN, c.steal(a, b, 0));
        assertEquals(before, c.total(List.of(a, b)), 1.0E-9);
        assertEquals(320, c.remaining(a), 1.0E-9);
        assertEquals(280, c.remaining(b), 1.0E-9);
        assertEquals(TimeBombClock.StealResult.ATTACKER_COOLDOWN, c.steal(a, b, 10));
        assertEquals(TimeBombClock.StealResult.PAIR_COOLDOWN, c.steal(b, a, 10), "no instant steal-back farming");
        assertEquals(TimeBombClock.StealResult.STOLEN, c.steal(b, a, t.pairCooldownTicks()));
    }

    @Test
    void teamingCannotCreateTime() {
        TimeBombClock c = clock();
        double before = c.total(List.of(a, b));
        for (long tick = 0; tick < 2000; tick += 10) {
            c.steal(a, b, tick);
            c.steal(b, a, tick + 5);
        }
        assertEquals(before, c.total(List.of(a, b)), 1.0E-9);
    }

    @Test
    void hazardsDrainFaster() {
        TimeBombClock c = clock();
        c.drain(1.0, Set.of(a), 2.5);
        assertEquals(297.5, c.remaining(a), 1.0E-9);
        assertEquals(299, c.remaining(b), 1.0E-9);
    }

    @Test
    void difficultyCurves() {
        assertEquals(1.0, TimeBombClock.drainRate(0, false, 0, t), 1.0E-9);
        assertEquals(t.drainLateMultiplier(), TimeBombClock.drainRate(t.drainRampSeconds() * 20L, false, 0, t), 1.0E-9);
        assertEquals(t.overtimeDrainStart(), TimeBombClock.drainRate(0, true, 0, t), 1.0E-9);
        assertEquals(t.overtimeDrainMax(), TimeBombClock.drainRate(0, true, 100_000, t), 1.0E-9);
        assertTrue(TimeBombClock.fragmentLifetime(0, t) > TimeBombClock.fragmentLifetime(10_000, t));
        assertTrue(TimeBombClock.fragmentInterval(0, t) < TimeBombClock.fragmentInterval(10_000, t), "fewer fragments later");
        assertEquals(2, TimeBombClock.maxFragments(1));
        assertEquals(8, TimeBombClock.maxFragments(100));
    }
}
