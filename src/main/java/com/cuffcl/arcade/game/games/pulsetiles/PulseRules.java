package com.cuffcl.arcade.game.games.pulsetiles;

import com.cuffcl.arcade.game.ColorZone;
import com.cuffcl.arcade.util.Cuboid;
import com.cuffcl.arcade.util.Vec3;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Pure Pulse Tiles rules: round timing, colour choice and safe-tile checks. */
public final class PulseRules {

    /** Vertical tolerance for standing on (or hopping just above) a tile. */
    public static final double STAND_TOLERANCE_BELOW = 0.5;
    public static final double STAND_TOLERANCE_ABOVE = 2.2;

    private PulseRules() {
    }

    /** Fastest reveal of the Final Pulse: three quarters of a second. */
    public static final int FINAL_MIN_TICKS = 15;

    /**
     * Reveal time of the {@code finalRound}-th round (0-based) of the Final Pulse: one tick shorter every
     * round, down to {@link #FINAL_MIN_TICKS}. Players who never miss would otherwise survive until the
     * time limit picks a winner at random; this way the overtime ends the match itself.
     */
    public static int finalRevealTicks(int finalRound, PulseTuning t) {
        int start = (int) Math.round(t.finalRevealSeconds() * 20);
        return Math.max(Math.min(start, FINAL_MIN_TICKS), start - Math.max(0, finalRound));
    }

    /** Reveal time for a round (1-based), getting shorter every {@code roundsPerStep} rounds. */
    public static int revealTicks(int round, boolean finalPulse, PulseTuning t) {
        double seconds;
        if (finalPulse) {
            seconds = t.finalRevealSeconds();
        } else {
            int step = Math.min(t.revealSeconds().size() - 1, Math.max(0, round - 1) / t.roundsPerStep());
            seconds = t.revealSeconds().get(step);
        }
        return (int) Math.round(seconds * 20);
    }

    /** Picks the target colour, never the same as the previous one when another exists. */
    public static ColorZone chooseTarget(List<ColorZone> available, ColorZone previous, Random random) {
        if (available.isEmpty()) {
            throw new IllegalArgumentException("No colours available");
        }
        List<ColorZone> options = new ArrayList<>(available);
        if (options.size() > 1) {
            options.remove(previous);
        }
        return options.get(random.nextInt(options.size()));
    }

    /** True if the feet position stands on (or just above) one of the regions. */
    public static boolean standsOn(Vec3 feet, List<Cuboid> regions) {
        for (Cuboid c : regions) {
            if (!c.containsColumn(feet.x(), feet.z())) {
                continue;
            }
            double top = c.maxY() + 1;
            if (feet.y() >= top - STAND_TOLERANCE_BELOW && feet.y() <= top + STAND_TOLERANCE_ABOVE) {
                return true;
            }
        }
        return false;
    }

    public static boolean isSafe(Vec3 feet, ColorZone target, Map<ColorZone, List<Cuboid>> tiles) {
        return standsOn(feet, tiles.getOrDefault(target, List.of()));
    }

    /** Colours that stay active in the final pulse; the rest black out. */
    public static List<ColorZone> finalColors(List<ColorZone> available, int keep, Random random) {
        return finalColors(available, keep, null, random);
    }

    /** As above; {@code called}, the colour players are running to right now, is always one of those that stay. */
    public static List<ColorZone> finalColors(List<ColorZone> available, int keep, ColorZone called, Random random) {
        List<ColorZone> shuffled = new ArrayList<>(available);
        Collections.shuffle(shuffled, random);
        if (called != null && shuffled.remove(called)) {
            shuffled.add(0, called);
        }
        return List.copyOf(shuffled.subList(0, Math.max(1, Math.min(keep, shuffled.size()))));
    }
}
