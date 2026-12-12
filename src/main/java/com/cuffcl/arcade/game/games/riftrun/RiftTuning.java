package com.cuffcl.arcade.game.games.riftrun;

import com.cuffcl.arcade.config.ConfigReader;

/** Rift Run tunables from {@code games.yml -> games.rift_run.tuning}. */
public record RiftTuning(double riftRadius, int pauseTicks, double timeMultiplier, int moveSettleTicks) {

    public static RiftTuning defaults() {
        return new RiftTuning(2.0, 30, 1.0, 20);
    }

    public static RiftTuning load(ConfigReader r) {
        RiftTuning d = defaults();
        return new RiftTuning(
                r.getDouble("rift-radius", d.riftRadius(), 1, 6),
                r.getInt("pause-ticks", d.pauseTicks(), 10, 100),
                r.getDouble("time-multiplier", d.timeMultiplier(), 0.5, 3),
                r.getInt("move-settle-ticks", d.moveSettleTicks(), 0, 60));
    }
}
