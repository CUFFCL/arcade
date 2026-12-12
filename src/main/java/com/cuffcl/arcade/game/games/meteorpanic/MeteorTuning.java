package com.cuffcl.arcade.game.games.meteorpanic;

import com.cuffcl.arcade.config.ConfigReader;

/** Meteor Panic tunables from {@code games.yml -> games.meteor_panic.tuning}. */
public record MeteorTuning(double radiusStart, double radiusLate, int warningStartTicks, int warningMinTicks,
                           double intervalStartSeconds, double intervalMinSeconds, int fallTicks, int lingerTicks,
                           int earlySeconds, int middleSeconds, double targetedFraction, double maxCoverage,
                           int extinctionIntervalSeconds, int extinctionWarningTicks, int extinctionSafeZones,
                           double extinctionSafeRadius) {

    /** Walking speed (blocks/tick) used to prove every warning can be escaped in time. */
    public static final double WALK_SPEED = 0.215;

    public static MeteorTuning defaults() {
        return new MeteorTuning(2.5, 3.5, 60, 34, 4.0, 2.2, 18, 30, 45, 110, 0.5, 0.45, 7, 70, 4, 3.0);
    }

    public static MeteorTuning load(ConfigReader r) {
        MeteorTuning d = defaults();
        int warnStart = r.getInt("warning-start-ticks", d.warningStartTicks(), 20, 200);
        double intervalStart = r.getDouble("interval-start-seconds", d.intervalStartSeconds(), 1, 20);
        int early = r.getInt("early-seconds", d.earlySeconds(), 5, 280);
        return new MeteorTuning(
                r.getDouble("radius-start", d.radiusStart(), 1, 8),
                r.getDouble("radius-late", d.radiusLate(), 1, 10),
                warnStart,
                r.getInt("warning-min-ticks", d.warningMinTicks(), 20, warnStart),
                intervalStart,
                r.getDouble("interval-min-seconds", d.intervalMinSeconds(), 1, intervalStart),
                r.getInt("fall-ticks", d.fallTicks(), 5, 59),
                r.getInt("linger-ticks", d.lingerTicks(), 0, 100),
                early,
                r.getInt("middle-seconds", Math.max(early, d.middleSeconds()), early, 290),
                r.getDouble("targeted-fraction", d.targetedFraction(), 0, 1),
                r.getDouble("max-coverage", d.maxCoverage(), 0.1, 0.8),
                r.getInt("extinction-interval-seconds", d.extinctionIntervalSeconds(), 3, 30),
                r.getInt("extinction-warning-ticks", d.extinctionWarningTicks(), 30, 200),
                r.getInt("extinction-safe-zones", d.extinctionSafeZones(), 1, 12),
                r.getDouble("extinction-safe-radius", d.extinctionSafeRadius(), 1.5, 8));
    }
}
