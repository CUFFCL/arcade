package com.cuffcl.arcade.game.riftrun;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.game.ColorZone;
import com.cuffcl.arcade.game.games.riftrun.RiftRules;
import com.cuffcl.arcade.util.Vec3;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class RiftRulesTest {

    private static List<Vec3> slots(int n) {
        List<Vec3> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            out.add(new Vec3(i * 8, 64, 0));
        }
        return out;
    }

    @Test
    void promptSafety() {
        RiftRules.Prompt enter = new RiftRules.Prompt(RiftRules.Kind.ENTER, ColorZone.PURPLE, null);
        assertTrue(enter.safe(ColorZone.PURPLE));
        assertFalse(enter.safe(ColorZone.RED));
        assertFalse(enter.safe(null));
        RiftRules.Prompt avoid = new RiftRules.Prompt(RiftRules.Kind.AVOID, ColorZone.RED, null);
        assertTrue(avoid.safe(null));
        assertTrue(avoid.safe(ColorZone.BLUE));
        assertFalse(avoid.safe(ColorZone.RED));
        RiftRules.Prompt either = new RiftRules.Prompt(RiftRules.Kind.ENTER_EITHER, ColorZone.BLUE, ColorZone.GREEN);
        assertTrue(either.safe(ColorZone.GREEN));
        assertFalse(either.safe(null));
        assertEquals("ENTER BLUE OR GREEN", either.text());
        assertEquals("DO NOT ENTER YELLOW", new RiftRules.Prompt(RiftRules.Kind.DO_NOT_ENTER, ColorZone.YELLOW, null).text());
    }

    @Test
    void harderPromptsOnlyAppearLater() {
        Random r = new Random(1);
        List<ColorZone> colors = List.of(ColorZone.RED, ColorZone.BLUE, ColorZone.GREEN);
        for (int i = 0; i < 300; i++) {
            assertEquals(RiftRules.Kind.ENTER, RiftRules.prompt(1, colors, r).kind());
            assertEquals(RiftRules.Kind.ENTER, RiftRules.prompt(2, colors, r).kind());
            assertTrue(RiftRules.prompt(3, colors, r).kind() != RiftRules.Kind.DO_NOT_ENTER);
        }
        assertTrue(RiftRules.roundTicks(1) > RiftRules.roundTicks(4));
        assertTrue(RiftRules.roundTicks(5) < RiftRules.roundTicks(4));
    }

    @Test
    void layoutAlwaysContainsTheTargetAndDecoysAreColourless() {
        Random r = new Random(2);
        for (int level = 1; level <= 5; level++) {
            for (int i = 0; i < 100; i++) {
                List<ColorZone> colors = List.of(ColorZone.RED, ColorZone.BLUE, ColorZone.GREEN, ColorZone.PURPLE);
                RiftRules.Prompt prompt = RiftRules.prompt(level, colors, r);
                List<RiftRules.Rift> rifts = RiftRules.layout(slots(8), colors, level, r);
                assertTrue(rifts.stream().anyMatch(rift -> prompt.first() == rift.color()));
                for (RiftRules.Rift rift : rifts) {
                    if (rift.decoy()) {
                        assertTrue(level >= 4);
                    }
                }
            }
        }
    }

    @Test
    void movingRiftsArriveBeforeTheDeadlineAndDecoysCountAsNothing() {
        RiftRules.Rift moving = new RiftRules.Rift(ColorZone.RED, new Vec3(0, 64, 0), new Vec3(10, 64, 0));
        assertEquals(5, moving.positionAt(0.5).x(), 1.0E-9);
        assertEquals(10, moving.positionAt(2).x(), 1.0E-9);
        RiftRules.Rift decoy = new RiftRules.Rift(null, new Vec3(20, 64, 0), new Vec3(20, 64, 0));
        assertEquals(ColorZone.RED, RiftRules.colorAt(new Vec3(10.5, 64, 0), List.of(moving, decoy), 1.0, 2));
        assertNull(RiftRules.colorAt(new Vec3(20, 64, 0), List.of(moving, decoy), 1.0, 2));
        assertNull(RiftRules.colorAt(new Vec3(10.5, 70, 0), List.of(moving), 1.0, 2));
    }

    @Test
    void standingOnTheCornerOfTheGlassDiscCountsAsInside() {
        // The disc is a square of half-size r (Transforms.flat); its corner is r * sqrt(2) from the
        // centre. A player visibly on red glass must count as in the red rift.
        RiftRules.Rift red = new RiftRules.Rift(ColorZone.RED, new Vec3(0, 64, 0), new Vec3(0, 64, 0));
        double judged = 2.0 + 0.25;
        assertEquals(ColorZone.RED, RiftRules.colorAt(new Vec3(1.9, 64, 1.9), List.of(red), 1.0, judged));
        assertEquals(ColorZone.RED, RiftRules.colorAt(new Vec3(-2.2, 64, 2.2), List.of(red), 1.0, judged));
        assertNull(RiftRules.colorAt(new Vec3(2.4, 64, 0), List.of(red), 1.0, judged));
        assertNull(RiftRules.colorAt(new Vec3(0, 64, -2.4), List.of(red), 1.0, judged));
    }
}
