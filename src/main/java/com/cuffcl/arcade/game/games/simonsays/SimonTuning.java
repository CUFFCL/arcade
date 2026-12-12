package com.cuffcl.arcade.game.games.simonsays;

import com.cuffcl.arcade.config.ConfigReader;

/** Simon Says tunables from {@code games.yml -> games.simon_says.tuning}. */
public record SimonTuning(int phaseTwoSeconds, int phaseThreeSeconds, int phaseFourSeconds, int strikesEarly,
                          int strikesLate, int latePhase, int typeCharsPerTick, int prefixCharsPerTick,
                          int typeBeatTicks, int pauseTicks, int stillGraceTicks,
                          int travelTicks, double centerRadius, double edgeFraction, double markerRadius,
                          double simonHeight, boolean voice, boolean mercyWhenEveryoneFails) {

    public static SimonTuning defaults() {
        return new SimonTuning(35, 80, 130, 2, 1, 4, 3, 1, 5, 24, 12, 60, 2.5, 0.7, 2.5, 7.0, true, true);
    }

    public static SimonTuning load(ConfigReader r) {
        SimonTuning d = defaults();
        int two = r.getInt("phase-two-seconds", d.phaseTwoSeconds(), 5, 280);
        int three = r.getInt("phase-three-seconds", Math.max(two, d.phaseThreeSeconds()), two, 285);
        int four = r.getInt("phase-four-seconds", Math.max(three, d.phaseFourSeconds()), three, 290);
        return new SimonTuning(two, three, four,
                r.getInt("strikes-early", d.strikesEarly(), 1, 5),
                r.getInt("strikes-late", d.strikesLate(), 1, 5),
                r.getInt("late-phase", d.latePhase(), 1, 5),
                r.getInt("type-chars-per-tick", d.typeCharsPerTick(), 1, 10),
                r.getInt("prefix-chars-per-tick", d.prefixCharsPerTick(), 1, 5),
                r.getInt("type-beat-ticks", d.typeBeatTicks(), 0, 20),
                r.getInt("pause-ticks", d.pauseTicks(), 5, 100),
                r.getInt("still-grace-ticks", d.stillGraceTicks(), 0, 20),
                r.getInt("travel-ticks", d.travelTicks(), 20, 160),
                r.getDouble("center-radius", d.centerRadius(), 1, 10),
                r.getDouble("edge-fraction", d.edgeFraction(), 0.3, 0.95),
                r.getDouble("marker-radius", d.markerRadius(), 1, 6),
                r.getDouble("simon-height", d.simonHeight(), 2, 30),
                r.getBoolean("voice", d.voice()),
                r.getBoolean("mercy-when-everyone-fails", d.mercyWhenEveryoneFails()));
    }
}
