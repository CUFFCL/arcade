package com.cuffcl.arcade.game.games.balley;

import com.cuffcl.arcade.config.ConfigReader;

/**
 * Balley tunables from {@code games.yml -> games.balley.tuning}. Speeds are in blocks per tick, turn rates in
 * radians per tick.
 *
 * @param turnRate     how sharply a ball turns towards its target when a chase begins
 * @param turnRateRamp how much sharper it turns for every second of the same chase
 * @param reactionTicks ticks after a chase begins in which the ball cannot hit its new target
 */
public record BalleyTuning(
        double baseSpeed,
        double speedIncrease,
        double maxSpeed,
        double overtimeSpeedMultiplier,
        int windowTicks,
        double windowMinDistance,
        double impactDistance,
        int maxGraceTicks,
        int whiffLockoutTicks,
        double turnRate,
        double turnRateRamp,
        int reactionTicks,
        int secondBallSeconds,
        int secondBallMinPlayers,
        int respawnDelayTicks,
        int introTicks,
        int playersPerExtraBall) {

    public static BalleyTuning defaults() {
        return new BalleyTuning(0.42, 0.065, 1.15, 1.2, 7, 3.2, 0.9, 4, 5, 0.2, 0.12, 10, 75, 6, 30, 60, 12);
    }

    public static BalleyTuning load(ConfigReader r) {
        BalleyTuning d = defaults();
        double base = r.getDouble("base-speed", d.baseSpeed(), 0.1, 1.5);
        return new BalleyTuning(
                base,
                r.getDouble("speed-increase", d.speedIncrease(), 0, 0.3),
                r.getDouble("max-speed", d.maxSpeed(), base, 3.0),
                r.getDouble("overtime-speed-multiplier", d.overtimeSpeedMultiplier(), 1.0, 3.0),
                r.getInt("window-ticks", d.windowTicks(), 3, 30),
                r.getDouble("window-min-distance", d.windowMinDistance(), 1.5, 10),
                r.getDouble("impact-distance", d.impactDistance(), 0.4, 2.0),
                r.getInt("max-grace-ticks", d.maxGraceTicks(), 0, 10),
                r.getInt("whiff-lockout-ticks", d.whiffLockoutTicks(), 0, 40),
                r.getDouble("turn-rate", d.turnRate(), 0.05, 1.0),
                r.getDouble("turn-rate-ramp", d.turnRateRamp(), 0, 2.0),
                r.getInt("reaction-ticks", d.reactionTicks(), 0, 40),
                r.getInt("second-ball-seconds", d.secondBallSeconds(), 10, 280),
                r.getInt("second-ball-min-players", d.secondBallMinPlayers(), 3, 100),
                r.getInt("respawn-delay-ticks", d.respawnDelayTicks(), 5, 200),
                r.getInt("intro-ticks", d.introTicks(), 20, 100),
                r.getInt("players-per-extra-ball", d.playersPerExtraBall(), 0, 100));
    }
}
