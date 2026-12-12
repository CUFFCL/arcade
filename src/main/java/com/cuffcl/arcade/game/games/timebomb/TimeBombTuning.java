package com.cuffcl.arcade.game.games.timebomb;

import com.cuffcl.arcade.config.ConfigReader;

/** Time Bomb tunables from {@code games.yml -> games.time_bomb.tuning}. */
public record TimeBombTuning(double startSeconds, double maxSeconds, double fragmentSeconds, double stealSeconds,
                             int attackerCooldownTicks, int pairCooldownTicks, double drainLateMultiplier,
                             int drainRampSeconds, double overtimeDrainStart, double overtimeDrainStep,
                             double overtimeDrainMax, int fragmentLifetimeStartTicks, int fragmentLifetimeEndTicks,
                             int fragmentIntervalStartTicks, int fragmentIntervalEndTicks, double pickupRadius,
                             int hazardsAfterSeconds, int hazardIntervalSeconds, int hazardDurationTicks,
                             double hazardRadius, double hazardMultiplier, int fragmentMaxActive) {

    public static TimeBombTuning defaults() {
        return new TimeBombTuning(15, 30, 3.0, 1.0, 60, 160, 1.35, 150, 2.0, 0.5, 3.5, 200, 100, 30, 70, 1.6,
                90, 15, 160, 3.0, 2.5, 16);
    }

    public static TimeBombTuning load(ConfigReader r) {
        TimeBombTuning d = defaults();
        double start = r.getDouble("start-seconds", d.startSeconds(), 3, 120);
        return new TimeBombTuning(start,
                r.getDouble("max-seconds", Math.max(start, d.maxSeconds()), start, 300),
                r.getDouble("fragment-seconds", d.fragmentSeconds(), 0.5, 30),
                r.getDouble("steal-seconds", d.stealSeconds(), 0, 10),
                r.getInt("attacker-cooldown-ticks", d.attackerCooldownTicks(), 0, 400),
                r.getInt("pair-cooldown-ticks", d.pairCooldownTicks(), 0, 1200),
                r.getDouble("drain-late-multiplier", d.drainLateMultiplier(), 1, 5),
                r.getInt("drain-ramp-seconds", d.drainRampSeconds(), 10, 300),
                r.getDouble("overtime-drain-start", d.overtimeDrainStart(), 1, 10),
                r.getDouble("overtime-drain-step", d.overtimeDrainStep(), 0, 5),
                r.getDouble("overtime-drain-max", d.overtimeDrainMax(), 1, 20),
                r.getInt("fragment-lifetime-start-ticks", d.fragmentLifetimeStartTicks(), 20, 1200),
                r.getInt("fragment-lifetime-end-ticks", d.fragmentLifetimeEndTicks(), 20, 1200),
                r.getInt("fragment-interval-start-ticks", d.fragmentIntervalStartTicks(), 5, 600),
                r.getInt("fragment-interval-end-ticks", d.fragmentIntervalEndTicks(), 5, 600),
                r.getDouble("pickup-radius", d.pickupRadius(), 0.5, 4),
                r.getInt("hazards-after-seconds", d.hazardsAfterSeconds(), 0, 290),
                r.getInt("hazard-interval-seconds", d.hazardIntervalSeconds(), 3, 120),
                r.getInt("hazard-duration-ticks", d.hazardDurationTicks(), 20, 600),
                r.getDouble("hazard-radius", d.hazardRadius(), 1, 10),
                r.getDouble("hazard-multiplier", d.hazardMultiplier(), 1, 10),
                r.getInt("fragment-max-active", d.fragmentMaxActive(), 1, 64));
    }
}
