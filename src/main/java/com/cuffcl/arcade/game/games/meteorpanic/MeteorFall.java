package com.cuffcl.arcade.game.games.meteorpanic;

import com.cuffcl.arcade.util.Vec3;

/**
 * The path a meteor takes: it comes in at an angle from {@code start} high above and accelerates
 * (eased quadratically) onto the exact impact point. The server moves the display along this path
 * one tick ahead, so the meteor the client draws touches the ground on the impact tick.
 */
public final class MeteorFall {

    private MeteorFall() {
    }

    /** Fall progress 0..1 to send at {@code tick} for a fall of {@code fallTicks} ending at {@code impactTick}. */
    public static double progressSentAt(long tick, long impactTick, int fallTicks) {
        long start = impactTick - fallTicks;
        double p = (tick + 1 - start) / (double) Math.max(1, fallTicks);
        return Math.max(0, Math.min(1, p));
    }

    /** Accelerating position along the straight line from {@code start} to {@code end}. */
    public static Vec3 position(Vec3 start, Vec3 end, double progress) {
        double eased = progress * progress;
        return start.add(end.subtract(start).multiply(eased));
    }

    /** Where the meteor starts: {@code height} above the impact, {@code offset} blocks sideways. */
    public static Vec3 start(Vec3 impact, double height, double offset, double angle) {
        return impact.add(Math.cos(angle) * offset, height, Math.sin(angle) * offset);
    }
}
