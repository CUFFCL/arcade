package com.cuffcl.arcade.game.voidgaze;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.game.games.voidgaze.GazeProgression;
import com.cuffcl.arcade.game.games.voidgaze.GazeProgression.Phase;
import org.junit.jupiter.api.Test;

/** Playtest: the Eye behaved the same from start to finish. It now evolves, readably and fairly. */
class GazeProgressionTest {

    @Test
    void earlyIsAFixedStareThenTheEyeMovesMoreAndMore() {
        assertEquals(Phase.EARLY, GazeProgression.phase(0, false));
        assertEquals(Phase.EARLY, GazeProgression.phase(GazeProgression.MID_FROM - 1, false));
        assertEquals(Phase.MID, GazeProgression.phase(GazeProgression.MID_FROM, false));
        assertEquals(Phase.LATE, GazeProgression.phase(GazeProgression.LATE_FROM, false));
        assertEquals(Phase.OVERTIME, GazeProgression.phase(1, true));
        assertEquals(0, GazeProgression.glideDegrees(Phase.EARLY));
        assertEquals(0, GazeProgression.sweep(Phase.EARLY, 15, 0.1, 0.16, 8));
        double mid = GazeProgression.sweep(Phase.MID, 15, 0.1, 0.16, 8);
        double late = GazeProgression.sweep(Phase.LATE, 15, 0.1, 0.16, 8);
        assertTrue(mid > 0 && late > mid, "faster later: " + mid + " " + late);
        assertTrue(GazeProgression.glideDegrees(Phase.LATE) > GazeProgression.glideDegrees(Phase.MID));
    }

    @Test
    void theSweepIsReadableOnAnyArena() {
        for (double radius : new double[] {3, 8, 15, 30, 60}) {
            for (Phase p : Phase.values()) {
                double sweep = GazeProgression.sweep(p, radius, 0.1, 0.16, 10);
                assertTrue(Math.toDegrees(sweep) <= GazeProgression.MAX_SWEEP_DEGREES + 1.0E-9, p + " r=" + radius);
                // the edge of the cone never moves faster than the configured edge speed
                assertTrue(sweep * Math.max(4, radius) <= 0.16 + 1.0E-9, p + " r=" + radius);
            }
        }
    }

    @Test
    void overtimeIsGentlerWithFewPlayersLeft() {
        assertTrue(GazeProgression.sweep(Phase.OVERTIME, 15, 0.1, 0.16, 3)
                < GazeProgression.sweep(Phase.OVERTIME, 15, 0.1, 0.16, 10));
        assertTrue(GazeProgression.secondEyeCone(70, 3) < GazeProgression.secondEyeCone(70, 10));
        assertTrue(GazeProgression.secondEyeCone(70, 10) < 70, "the second Eye is never wider than the first");
    }
}
