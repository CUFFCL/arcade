package com.cuffcl.arcade.game.games.beaconblitz;

import com.cuffcl.arcade.config.ConfigReader;

/** Beacon Blitz tunables from {@code games.yml -> games.beacon_blitz.tuning}. */
public record BeaconTuning(double captureRadius, double captureHeight, int relocateMinSeconds, int relocateMaxSeconds,
                           int relocateWarningTicks, int targetScoreBase, double targetScorePerPlayer,
                           int targetScoreMax, boolean contestedScores, int overtimeCaptureSeconds,
                           double knockback, int knockbackCooldownTicks) {

    public static BeaconTuning defaults() {
        return new BeaconTuning(3.5, 3.0, 10, 20, 60, 20, 0.25, 30, true, 5, 0.55, 10);
    }

    public static BeaconTuning load(ConfigReader r) {
        BeaconTuning d = defaults();
        int min = r.getInt("relocate-min-seconds", d.relocateMinSeconds(), 4, 120);
        return new BeaconTuning(
                r.getDouble("capture-radius", d.captureRadius(), 1.5, 12),
                r.getDouble("capture-height", d.captureHeight(), 1, 10),
                min,
                r.getInt("relocate-max-seconds", Math.max(min, d.relocateMaxSeconds()), min, 180),
                r.getInt("relocate-warning-ticks", d.relocateWarningTicks(), 0, 200),
                r.getInt("target-score-base", d.targetScoreBase(), 5, 200),
                r.getDouble("target-score-per-player", d.targetScorePerPlayer(), 0, 5),
                r.getInt("target-score-max", d.targetScoreMax(), 5, 300),
                r.getBoolean("contested-scores", d.contestedScores()),
                r.getInt("overtime-capture-seconds", d.overtimeCaptureSeconds(), 1, 30),
                r.getDouble("knockback", d.knockback(), 0, 1.5),
                r.getInt("knockback-cooldown-ticks", d.knockbackCooldownTicks(), 0, 100));
    }
}
