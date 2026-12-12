package com.cuffcl.arcade.game.games.simonsays.challenge;

/** Simon difficulty phases. Response times are base values in ticks before per-template extras. */
public enum SimonPhase {
    /** Simple commands, mostly real, about 3.5 seconds. */
    ONE(1, 0.82, 70),
    /** More decoys, location commands, two-step instructions, about 2.8 seconds. */
    TWO(2, 0.68, 56),
    /** Memory tasks, sequences, believable decoys, about 2.3 seconds. */
    THREE(3, 0.6, 46),
    /** Compound instructions, rapid alternation, dynamic markers, about 1.8 seconds. */
    FOUR(4, 0.55, 36),
    /** Simon's final round: sudden death, 1.5-1.6 seconds. */
    FINAL(5, 0.55, 31);

    private final int level;
    private final double realChance;
    private final int baseResponseTicks;

    SimonPhase(int level, double realChance, int baseResponseTicks) {
        this.level = level;
        this.realChance = realChance;
        this.baseResponseTicks = baseResponseTicks;
    }

    public int level() {
        return level;
    }

    public double realChance() {
        return realChance;
    }

    public int baseResponseTicks() {
        return baseResponseTicks;
    }

    /** Phase for the elapsed match time. */
    public static SimonPhase forElapsed(long seconds, boolean overtime, int phaseTwoAt, int phaseThreeAt, int phaseFourAt) {
        if (overtime) {
            return FINAL;
        }
        if (seconds >= phaseFourAt) {
            return FOUR;
        }
        if (seconds >= phaseThreeAt) {
            return THREE;
        }
        return seconds >= phaseTwoAt ? TWO : ONE;
    }
}
