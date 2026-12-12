package com.cuffcl.arcade.util;

import java.util.Random;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GeometryTest {

    @Test
    void cuboidContainsInclusiveBlocks() {
        Cuboid c = Cuboid.of(10, 5, 10, 0, 0, 0);
        assertEquals(new Cuboid(0, 0, 0, 10, 5, 10), c);
        assertTrue(c.contains(10.9, 5.9, 10.9));
        assertFalse(c.contains(11.0, 5.0, 5.0));
        assertTrue(c.contains(0.0, 0, 0));
        assertFalse(c.contains(-0.1, 0, 0));
        assertEquals(11L * 6 * 11, c.volume());
        assertTrue(c.isStandingOn(5.5, 6.0, 5.5, 0.1));
    }

    @Test
    void invalidCuboidRejected() {
        assertThrows(IllegalArgumentException.class, () -> new Cuboid(1, 0, 0, 0, 0, 0));
    }

    @Test
    void wrapAngles() {
        assertEquals(0, MathUtil.wrapRadians(MathUtil.TAU), 1.0E-9);
        assertEquals(-Math.PI / 2, MathUtil.wrapRadians(3 * Math.PI / 2), 1.0E-9);
        assertEquals(-90, MathUtil.wrapDegrees(270), 1.0E-9);
        assertEquals(180, MathUtil.wrapDegrees(-180), 1.0E-9);
        assertEquals(Math.PI / 2, MathUtil.angleDistance(0.1, 0.1 + Math.PI / 2), 1.0E-9);
    }

    @Test
    void minecraftYawConventions() {
        Vec3 south = MathUtil.yawToDirection(0);
        assertEquals(1, south.z(), 1.0E-9);
        Vec3 west = MathUtil.yawToDirection(90);
        assertEquals(-1, west.x(), 1.0E-9);
        assertEquals(0, MathUtil.yawTowards(Vec3.ZERO, new Vec3(0, 0, 5)), 1.0E-9);
        assertEquals(90, MathUtil.yawTowards(Vec3.ZERO, new Vec3(-5, 0, 0)), 1.0E-9);
        assertTrue(MathUtil.pitchTowards(Vec3.ZERO, new Vec3(0, 5, 0.001)) < -80);
    }

    @Test
    void tickFormatting() {
        assertEquals("4:12", Ticks.formatClock(252 * 20));
        assertEquals("4m 12s", Ticks.formatDuration(252 * 20));
        assertEquals("12.4", Ticks.formatTenths(248));
        assertEquals(3, Ticks.pingCompensation(130, 3));
        assertEquals(3, Ticks.pingCompensation(5000, 3));
        assertEquals(0, Ticks.pingCompensation(0, 3));
    }

    @Test
    void progressBar() {
        assertEquals(String.valueOf(ProgressBar.FILLED).repeat(4) + String.valueOf(ProgressBar.EMPTY).repeat(4),
                ProgressBar.render(12, 24, 8));
        assertEquals(String.valueOf(ProgressBar.FILLED).repeat(8), ProgressBar.render(24, 24, 8));
    }

    @Test
    void weightedPickerIgnoresNonPositiveWeights() {
        WeightedPicker<String> picker = new WeightedPicker<String>().add("a", 0).add("b", -1).add("c", 2);
        assertEquals(1, picker.size());
        assertEquals("c", picker.pick(new Random(1)).orElseThrow());
    }
}
