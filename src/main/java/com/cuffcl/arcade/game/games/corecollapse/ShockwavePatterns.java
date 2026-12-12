package com.cuffcl.arcade.game.games.corecollapse;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Builds wave patterns and proves they are fair: at every radius, consecutive waves either pass
 * within one jump of each other or leave enough time to land and jump again.
 */
public final class ShockwavePatterns {

    /** Pattern families, unlocked as difficulty rises. */
    public enum Pattern { SINGLE, DOUBLE, DELAYED_DOUBLE, INWARD, ALTERNATING, FAKE, STAGGERED }

    /** Ticks between two waves that a single jump clears both. */
    public static final int JUMP_COVER_TICKS = 2;
    /** Minimum ticks between waves that require separate jumps. */
    public static final int MIN_GAP_TICKS = 16;
    /** Speed factor of the second wave in a delayed double. */
    static final double FAST_FOLLOWER = 1.15;

    private ShockwavePatterns() {
    }

    /** Patterns available at a difficulty stage (0 = opening, 1 = middle, 2+ = late). */
    public static List<Pattern> available(int stage) {
        List<Pattern> list = new ArrayList<>(List.of(Pattern.SINGLE));
        if (stage >= 1) {
            list.addAll(List.of(Pattern.DOUBLE, Pattern.DELAYED_DOUBLE, Pattern.INWARD));
        }
        if (stage >= 2) {
            list.addAll(List.of(Pattern.ALTERNATING, Pattern.FAKE, Pattern.STAGGERED));
        }
        return list;
    }

    public static Pattern choose(int stage, Pattern previous, Random random) {
        List<Pattern> options = available(stage);
        if (options.size() > 1) {
            options.remove(previous);
        }
        return options.get(random.nextInt(options.size()));
    }

    /**
     * Builds the waves of a pattern.
     *
     * @param inner  radius just outside the core where outward waves start
     * @param outer  arena floor radius
     */
    public static List<Shockwave> build(Pattern pattern, long start, double inner, double outer, double speed,
                                        double height, double thickness) {
        List<Shockwave> waves = new ArrayList<>();
        long travel = (long) Math.ceil((outer - inner) / speed);
        switch (pattern) {
            case SINGLE -> waves.add(out(start, inner, outer, speed, height, thickness));
            case DOUBLE -> {
                waves.add(out(start, inner, outer, speed, height, thickness));
                waves.add(out(start + MIN_GAP_TICKS + 4, inner, outer, speed, height, thickness));
            }
            case DELAYED_DOUBLE -> {
                // The faster second wave gains on the first; delay it enough that it never closes
                // the gap below the minimum, even at the arena edge.
                double catchUp = (outer - inner) / speed * (1 - 1 / FAST_FOLLOWER);
                long delay = MIN_GAP_TICKS + 4 + (long) Math.ceil(catchUp);
                waves.add(out(start, inner, outer, speed, height, thickness));
                waves.add(out(start + delay, inner, outer, speed * FAST_FOLLOWER, height, thickness));
            }
            case INWARD -> waves.add(in(start, inner, outer, speed, height, thickness));
            case ALTERNATING -> {
                waves.add(out(start, inner, outer, speed, height, thickness));
                waves.add(in(start + travel + MIN_GAP_TICKS, inner, outer, speed, height, thickness));
            }
            case FAKE -> {
                // A charge with no wave: tests patience. Nothing to dodge.
            }
            case STAGGERED -> {
                for (int i = 0; i < 3; i++) {
                    waves.add(out(start + i * (MIN_GAP_TICKS + 2L), inner, outer, speed, height, thickness));
                }
            }
            default -> throw new IllegalStateException();
        }
        return waves;
    }

    private static Shockwave out(long start, double inner, double outer, double speed, double h, double t) {
        return new Shockwave(start, inner, outer, speed, h, t);
    }

    private static Shockwave in(long start, double inner, double outer, double speed, double h, double t) {
        return new Shockwave(start, outer, inner, speed, h, t);
    }

    /**
     * A set of waves is fair when, at every sampled radius, consecutive crossings are either
     * within {@link #JUMP_COVER_TICKS} (one jump clears both) or at least {@link #MIN_GAP_TICKS}
     * apart (time to land and jump again).
     */
    public static boolean isFair(List<Shockwave> waves, double inner, double outer) {
        for (double r = inner; r <= outer; r += 0.25) {
            List<Long> crossings = new ArrayList<>();
            for (Shockwave w : waves) {
                long t = w.crossingTick(r);
                if (t >= 0) {
                    crossings.add(t);
                }
            }
            Collections.sort(crossings);
            for (int i = 1; i < crossings.size(); i++) {
                long gap = crossings.get(i) - crossings.get(i - 1);
                if (gap > JUMP_COVER_TICKS && gap < MIN_GAP_TICKS) {
                    return false;
                }
            }
        }
        return true;
    }
}
