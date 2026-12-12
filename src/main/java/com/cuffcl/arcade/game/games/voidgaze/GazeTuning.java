package com.cuffcl.arcade.game.games.voidgaze;

import com.cuffcl.arcade.config.ConfigReader;

/** Void Gaze tunables from {@code games.yml -> games.void_gaze.tuning}. */
public record GazeTuning(int idleStartTicks, int idleEndTicks, int warningStartTicks, int warningEndTicks,
                         int openTicks, int closeTicks, int rampSeconds, double coneDegrees, int checkInterval,
                         int checkGraceTicks, int doubleGazeSeconds, double finalSweepDegreesPerTick,
                         double eyeScale, double campRadius, int campTicks, int campWarnTicks,
                         int campDestabilizeTicks, int coverGoneTicks, double sweepEdgeSpeedMid,
                         double sweepEdgeSpeedLate, boolean overtimeSecondEye, int overtimePermanentCover) {

    public static GazeTuning defaults() {
        return new GazeTuning(70, 30, 60, 30, 40, 14, 140, 70, 4, 4, 90, 1.1, 6.0, 5.0, 100, 30, 30, 120, 0.10, 0.16,
                true, 40);
    }

    public CoverDecay.Settings cover() {
        return new CoverDecay.Settings(campRadius, campTicks, campWarnTicks, campDestabilizeTicks);
    }

    public static GazeTuning load(ConfigReader r) {
        GazeTuning d = defaults();
        return new GazeTuning(
                r.getInt("idle-start-ticks", d.idleStartTicks(), 10, 400),
                r.getInt("idle-end-ticks", d.idleEndTicks(), 10, 400),
                r.getInt("warning-start-ticks", d.warningStartTicks(), 20, 200),
                r.getInt("warning-end-ticks", d.warningEndTicks(), 20, 200),
                r.getInt("open-ticks", d.openTicks(), 10, 200),
                r.getInt("close-ticks", d.closeTicks(), 5, 60),
                r.getInt("ramp-seconds", d.rampSeconds(), 10, 300),
                r.getDouble("cone-degrees", d.coneDegrees(), 15, 180),
                r.getInt("check-interval", d.checkInterval(), 1, 20),
                r.getInt("check-grace-ticks", d.checkGraceTicks(), 0, 20),
                r.getInt("double-gaze-seconds", d.doubleGazeSeconds(), 10, 290),
                r.getDouble("final-sweep-degrees-per-tick", d.finalSweepDegreesPerTick(), 0.1, 6),
                r.getDouble("eye-scale", d.eyeScale(), 1, 20),
                r.getDouble("camp-radius", d.campRadius(), 2, 16),
                r.getInt("camp-ticks", d.campTicks(), 20, 1200),
                r.getInt("camp-warning-ticks", d.campWarnTicks(), 10, 200),
                r.getInt("camp-destabilize-ticks", d.campDestabilizeTicks(), 10, 200),
                r.getInt("cover-gone-ticks", d.coverGoneTicks(), 20, 600),
                r.getDouble("sweep-edge-speed-mid", d.sweepEdgeSpeedMid(), 0, 0.5),
                r.getDouble("sweep-edge-speed-late", d.sweepEdgeSpeedLate(), 0, 0.5),
                r.getBoolean("overtime-second-eye", d.overtimeSecondEye()),
                r.getInt("overtime-permanent-cover-blocks", d.overtimePermanentCover(), 0, 200));
    }
}
