package com.cuffcl.arcade.game.games.timebomb;

import com.cuffcl.arcade.util.MathUtil;

/**
 * How many time fragments should be on the field at once. Pure, so the balance can be tested for
 * any lobby size.
 *
 * <pre>
 * base      = 1 + 4 * ln(1 + alive / 4)            2: 2.6   5: 4.2   10: 6.0   20: 8.2   50: 11.4
 * pressure  = clamp(1 + (12 - averageClock) / 20, 0.7, 1.4)   low clocks: more help, high: less
 * phase     = 0.6 in overtime (scarcity ends the match), otherwise 1
 * desired   = clamp(round(base * pressure * phase), minimum, min(maxActive, 60% of the spots))
 * </pre>
 *
 * The logarithm keeps growth sub-linear: a 50-player lobby gets about four times the fragments of a
 * two-player match, never 25 times, and the entity count stays bounded by {@code maxActive}. As
 * players die, {@code alive} drops and so does the target; surplus fragments just expire.
 */
public final class FragmentBudget {

    /** Clock level (seconds) at which the pressure term is neutral. */
    static final double NEUTRAL_CLOCK = 12;

    private FragmentBudget() {
    }

    public static double base(int alive) {
        return 1 + 4 * Math.log(1 + Math.max(0, alive) / 4.0);
    }

    public static double pressure(double averageClockSeconds) {
        return MathUtil.clamp(1 + (NEUTRAL_CLOCK - averageClockSeconds) / 20.0, 0.7, 1.4);
    }

    /**
     * Target number of active fragments.
     *
     * @param alive          alive players
     * @param averageClock   mean remaining seconds on the alive players' clocks
     * @param overtime       whether the match is in overtime
     * @param spots          number of places a fragment can appear
     * @param maxActive      hard cap on fragment entities
     */
    public static int desired(int alive, double averageClock, boolean overtime, int spots, int maxActive) {
        if (alive <= 0 || spots <= 0) {
            return 0;
        }
        double raw = base(alive) * pressure(averageClock) * (overtime ? 0.6 : 1.0);
        int minimum = overtime ? 1 : Math.min(2, alive);
        int spotCap = Math.max(1, (int) Math.floor(spots * 0.6));
        int cap = Math.max(1, Math.min(maxActive, spotCap));
        return MathUtil.clamp((int) Math.round(raw), Math.min(minimum, cap), cap);
    }

    /**
     * Ticks until the next spawn: the normal interval when one fragment is missing, faster when the
     * field is further below its target, never faster than every 5 ticks.
     */
    public static int spawnInterval(int baseInterval, int active, int desired) {
        int missing = desired - active;
        if (missing <= 0) {
            return baseInterval;
        }
        return Math.max(5, baseInterval / Math.min(4, missing));
    }
}
