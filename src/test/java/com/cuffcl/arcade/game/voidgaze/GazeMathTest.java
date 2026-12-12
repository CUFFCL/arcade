package com.cuffcl.arcade.game.voidgaze;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.game.games.voidgaze.GazeMath;
import com.cuffcl.arcade.util.Vec3;
import org.junit.jupiter.api.Test;

class GazeMathTest {

    private final Vec3 eye = new Vec3(0, 80, 0);
    private final double half = Math.toRadians(35);

    @Test
    void coneContainsOnlyPlayersInFront() {
        assertTrue(GazeMath.inCone(eye, 0, half, new Vec3(10, 64, 2)));
        assertFalse(GazeMath.inCone(eye, 0, half, new Vec3(-10, 64, 0)));
        assertFalse(GazeMath.inCone(eye, 0, half, new Vec3(5, 64, 10)));
        assertTrue(GazeMath.inCone(eye, Math.PI / 2, half, new Vec3(0, 64, 10)));
    }

    @Test
    void coverHidesFullyCoveredPlayers() {
        Vec3 feet = new Vec3(10, 64, 0);
        assertFalse(GazeMath.exposed(eye, 0, half, feet, (from, to) -> false), "both rays blocked = hidden");
        assertTrue(GazeMath.exposed(eye, 0, half, feet, (from, to) -> to.y() > 65.3), "visible head = exposed");
        assertTrue(GazeMath.exposed(eye, 0, half, feet, (from, to) -> true));
        // Cover 1.5 blocks high (a block and a slab): a standing player's head shows above it, a
        // sneaking player (1.5 tall, eyes at 1.27) is hidden on screen and must be hidden here too.
        GazeMath.LineOfSight slabWall = (from, to) -> to.y() >= feet.y() + 1.5;
        assertTrue(GazeMath.exposed(eye, 0, half, feet, 1.62, 1.8, slabWall), "standing head above the cover");
        assertFalse(GazeMath.exposed(eye, 0, half, feet, 1.27, 1.5, slabWall), "sneaking behind the cover");
    }

    @Test
    void playersOutsideTheConeCostNoRayTraces() {
        int[] rays = {0};
        GazeMath.exposed(eye, 0, half, new Vec3(-10, 64, 0), (from, to) -> {
            rays[0]++;
            return true;
        });
        assertEquals(0, rays[0]);
    }

    @Test
    void timingRampsTowardsTheLateValue() {
        assertEquals(60, GazeMath.ramp(0, 1000, 60, 30));
        assertEquals(45, GazeMath.ramp(500, 1000, 60, 30));
        assertEquals(30, GazeMath.ramp(5000, 1000, 60, 30));
    }
}
