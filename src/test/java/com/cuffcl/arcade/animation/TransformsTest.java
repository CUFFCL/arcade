package com.cuffcl.arcade.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.cuffcl.arcade.support.ArcadeTestBase;
import org.bukkit.Location;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/**
 * Real client, Sky Sweep: during a one-second brake the stopped bar jumped back and slid forward about ten times. Each
 * update sent the interpolation delay with no new target, and that restarts the client's last interpolation.
 */
class TransformsTest extends ArcadeTestBase {

    private static Transformation turned(float angle) {
        return new Transformation(new Vector3f(1, 0, 0), new AxisAngle4f(angle, 0, 1, 0), new Vector3f(2, 1, 1),
                new AxisAngle4f());
    }

    @Test
    void anUnchangedTargetDoesNotRestartTheClientsInterpolation() {
        BlockDisplay display = arenaWorld.spawn(new Location(arenaWorld, 0.5, 80, 0.5), BlockDisplay.class);
        Transforms.animate(display, turned(0.5f), 2);
        display.setInterpolationDelay(7);

        // MockBukkit keeps a matrix, so what it reads back is not the value it was given; Paper keeps the values
        // (qa: sweep_brake measures this on a real server)
        Transforms.animate(display, display.getTransformation(), 2);
        assertEquals(7, display.getInterpolationDelay(), "same target: nothing is sent, the bar holds still");

        Transforms.animate(display, turned(0.6f), 2);
        assertEquals(0, display.getInterpolationDelay(), "control: a new target starts a new interpolation");
    }

    @Test
    void theSlowestBarStillCountsAsMoving() {
        BlockDisplay display = arenaWorld.spawn(new Location(arenaWorld, 0.5, 80, 0.5), BlockDisplay.class);
        Transforms.animate(display, turned(0.5f), 2);
        display.setInterpolationDelay(7);
        // round 1 turns 0.018 rad per tick and updates every 2 ticks
        Transforms.animate(display, turned(0.5f + 0.036f), 2);
        assertEquals(0, display.getInterpolationDelay());
    }
}
