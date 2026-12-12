package com.cuffcl.arcade.game.games.corecollapse;

import com.cuffcl.arcade.config.ConfigReader;

/** Core Collapse tunables from {@code games.yml -> games.core_collapse.tuning}. */
public record CoreTuning(double waveSpeed, double waveHeight, double waveThickness, double coreRadius,
                         int chargeTicks, int overtimeChargeTicks, double intervalStartSeconds,
                         double intervalMinSeconds, double overtimeIntervalSeconds, double overtimeSpeedMultiplier,
                         int stageTwoSeconds, int stageThreeSeconds, int segments) {

    public static CoreTuning defaults() {
        return new CoreTuning(0.32, 0.75, 0.8, 2.5, 30, 20, 4.5, 3.0, 2.4, 1.25, 40, 90, 24);
    }

    public static CoreTuning load(ConfigReader r) {
        CoreTuning d = defaults();
        double start = r.getDouble("interval-start-seconds", d.intervalStartSeconds(), 1.5, 15);
        int stage2 = r.getInt("stage-two-seconds", d.stageTwoSeconds(), 5, 280);
        return new CoreTuning(
                r.getDouble("wave-speed", d.waveSpeed(), 0.1, 1.0),
                r.getDouble("wave-height", d.waveHeight(), 0.4, 1.2),
                r.getDouble("wave-thickness", d.waveThickness(), 0.3, 2.0),
                r.getDouble("core-radius", d.coreRadius(), 1, 8),
                r.getInt("charge-ticks", d.chargeTicks(), 10, 100),
                r.getInt("overtime-charge-ticks", d.overtimeChargeTicks(), 10, 100),
                start,
                r.getDouble("interval-min-seconds", d.intervalMinSeconds(), 1.2, start),
                r.getDouble("overtime-interval-seconds", d.overtimeIntervalSeconds(), 1.2, 15),
                r.getDouble("overtime-speed-multiplier", d.overtimeSpeedMultiplier(), 1, 2.5),
                stage2,
                r.getInt("stage-three-seconds", Math.max(stage2, d.stageThreeSeconds()), stage2, 290),
                r.getInt("segments", d.segments(), 8, 64));
    }
}
