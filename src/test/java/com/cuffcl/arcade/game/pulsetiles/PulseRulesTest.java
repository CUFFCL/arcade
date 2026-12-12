package com.cuffcl.arcade.game.pulsetiles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.game.ColorZone;
import com.cuffcl.arcade.game.games.pulsetiles.PulseRules;
import com.cuffcl.arcade.game.games.pulsetiles.PulseTuning;
import com.cuffcl.arcade.util.Cuboid;
import com.cuffcl.arcade.util.Vec3;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

class PulseRulesTest {

    private final PulseTuning t = PulseTuning.defaults();
    private final Map<ColorZone, List<Cuboid>> tiles = Map.of(
            ColorZone.RED, List.of(new Cuboid(0, 63, 0, 4, 63, 4)),
            ColorZone.BLUE, List.of(new Cuboid(6, 63, 0, 10, 63, 4)),
            ColorZone.GREEN, List.of(new Cuboid(0, 63, 6, 4, 63, 10)));

    @Test
    void revealTimeShrinksFiveFourThreeTwoOneAndAHalf() {
        assertEquals(100, PulseRules.revealTicks(1, false, t));
        assertEquals(100, PulseRules.revealTicks(2, false, t));
        assertEquals(80, PulseRules.revealTicks(3, false, t));
        assertEquals(60, PulseRules.revealTicks(5, false, t));
        assertEquals(40, PulseRules.revealTicks(7, false, t));
        assertEquals(30, PulseRules.revealTicks(9, false, t));
        assertEquals(30, PulseRules.revealTicks(50, false, t));
        assertEquals(25, PulseRules.revealTicks(1, true, t));
    }

    @Test
    void theFinalPulseGetsFasterUntilSomeoneMisses() {
        assertEquals(25, PulseRules.finalRevealTicks(0, t), "starts at final-reveal-seconds");
        assertEquals(24, PulseRules.finalRevealTicks(1, t));
        assertEquals(15, PulseRules.finalRevealTicks(10, t));
        assertEquals(15, PulseRules.finalRevealTicks(500, t), "never below three quarters of a second");
        int total = 0;
        for (int r = 0; r < 12; r++) {
            total += PulseRules.finalRevealTicks(r, t);
        }
        assertTrue(total < 12 * 25, "it really speeds up");
    }

    @Test
    void correctZoneIsSafeWrongZoneIsNot() {
        assertTrue(PulseRules.isSafe(new Vec3(2.5, 64, 2.5), ColorZone.RED, tiles));
        assertFalse(PulseRules.isSafe(new Vec3(8.5, 64, 2.5), ColorZone.RED, tiles));
        assertFalse(PulseRules.isSafe(new Vec3(5.5, 64, 2.5), ColorZone.RED, tiles), "gaps between tiles are unsafe");
        assertTrue(PulseRules.isSafe(new Vec3(2.5, 65.0, 2.5), ColorZone.RED, tiles), "a small hop still counts");
        assertFalse(PulseRules.isSafe(new Vec3(2.5, 70, 2.5), ColorZone.RED, tiles), "flying far above does not count");
    }

    @Test
    void targetNeverRepeatsBackToBack() {
        Random r = new Random(1);
        ColorZone previous = null;
        for (int i = 0; i < 500; i++) {
            ColorZone next = PulseRules.chooseTarget(List.of(ColorZone.RED, ColorZone.BLUE, ColorZone.GREEN), previous, r);
            assertNotEquals(previous, next);
            previous = next;
        }
    }

    @Test
    void finalPulseKeepsFewerColours() {
        List<ColorZone> keep = PulseRules.finalColors(List.of(ColorZone.RED, ColorZone.BLUE, ColorZone.GREEN,
                ColorZone.YELLOW), 2, new Random(2));
        assertEquals(2, keep.size());
    }
}
