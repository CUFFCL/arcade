package com.cuffcl.arcade.game.corecollapse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.game.games.corecollapse.Shockwave;
import com.cuffcl.arcade.game.games.corecollapse.ShockwavePatterns;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class ShockwaveTest {

    /** Feet heights of a vanilla jump, tick by tick. */
    private static final double[] JUMP = {0, 0.42, 0.753, 1.001, 1.166, 1.249, 1.252, 1.177, 1.025, 0.8, 0.505, 0.135, 0};

    @Test
    void radiusMovesLinearlyAndClamps() {
        Shockwave w = new Shockwave(100, 2, 12, 0.5, 0.75, 0.8);
        assertEquals(2, w.radiusAt(90), 1.0E-9);
        assertEquals(7, w.radiusAt(110), 1.0E-9);
        assertEquals(12, w.radiusAt(500), 1.0E-9);
        assertEquals(120, w.endTick());
        assertEquals(110, w.crossingTick(7));
        assertEquals(-1, w.crossingTick(20));
        Shockwave in = new Shockwave(0, 12, 2, 0.5, 0.75, 0.8);
        assertEquals(8, in.radiusAt(8), 1.0E-9);
        assertFalse(in.outward());
    }

    @Test
    void standingPlayerIsHitJumpingPlayerIsNot() {
        Shockwave w = new Shockwave(0, 2, 20, 0.32, 0.75, 0.8);
        double distance = 10;
        long arrive = w.crossingTick(distance);
        boolean standingHit = false;
        for (long t = arrive - 5; t <= arrive + 5; t++) {
            standingHit |= w.hits(distance, 0, t, 0, 0.3);
        }
        assertTrue(standingHit);
        boolean jumpingHit = false;
        long jumpStart = arrive - 5;
        for (long t = arrive - 5; t <= arrive + 5; t++) {
            int i = (int) (t - jumpStart);
            double feet = i < JUMP.length ? JUMP[i] : 0;
            jumpingHit |= w.hits(distance, feet, t, 0, 0.3);
        }
        assertFalse(jumpingHit, "a well-timed jump clears the wave");
    }

    @Test
    void fastWavesCannotTunnelThroughPlayers() {
        Shockwave w = new Shockwave(0, 2, 40, 2.5, 0.75, 0.3);
        boolean hit = false;
        for (long t = 0; t < 30; t++) {
            hit |= w.hits(13.3, 0, t, 0, 0.3);
        }
        assertTrue(hit, "swept collision detects players between two sampled positions");
    }

    @Test
    void latencyCompensationEvaluatesAgainstAnOlderWave() {
        Shockwave w = new Shockwave(0, 2, 20, 0.5, 0.75, 0.8);
        long arrive = w.crossingTick(10);
        assertTrue(w.hits(10, 0, arrive, 0, 0.3));
        assertFalse(w.hits(10, 0, arrive, 4, 0.3), "with 4 ticks of lag the wave had not reached the player yet");
        assertTrue(w.hits(10, 0, arrive + 4, 4, 0.3));
    }

    @ParameterizedTest
    @EnumSource(ShockwavePatterns.Pattern.class)
    void builtInPatternsAreFairOnTypicalArenas(ShockwavePatterns.Pattern pattern) {
        for (double outer : new double[] {8, 15, 25, 35}) {
            for (double speed : new double[] {0.25, 0.32, 0.4}) {
                List<Shockwave> waves = ShockwavePatterns.build(pattern, 0, 2.5, outer, speed, 0.75, 0.8);
                assertTrue(ShockwavePatterns.isFair(waves, 2.5, outer), pattern + " outer=" + outer + " speed=" + speed);
            }
        }
    }

    @Test
    void unfairPatternIsDetected() {
        List<Shockwave> waves = List.of(new Shockwave(0, 2, 20, 0.3, 0.75, 0.8), new Shockwave(8, 2, 20, 0.3, 0.75, 0.8));
        assertFalse(ShockwavePatterns.isFair(waves, 2, 20), "8 ticks apart is too close to jump twice");
    }

    @Test
    void patternsUnlockWithDifficulty() {
        assertEquals(1, ShockwavePatterns.available(0).size());
        assertTrue(ShockwavePatterns.available(1).contains(ShockwavePatterns.Pattern.INWARD));
        assertTrue(ShockwavePatterns.available(2).contains(ShockwavePatterns.Pattern.STAGGERED));
        assertTrue(ShockwavePatterns.build(ShockwavePatterns.Pattern.FAKE, 0, 2, 20, 0.3, 0.75, 0.8).isEmpty());
    }
}
