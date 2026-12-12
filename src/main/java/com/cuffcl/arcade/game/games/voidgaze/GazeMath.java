package com.cuffcl.arcade.game.games.voidgaze;

import com.cuffcl.arcade.util.MathUtil;
import com.cuffcl.arcade.util.Vec3;

/** Pure Void Gaze geometry and timing. */
public final class GazeMath {

    /** Line of sight check, implemented with block ray traces by the game and by fakes in tests. */
    @FunctionalInterface
    public interface LineOfSight {
        boolean clear(Vec3 from, Vec3 to);
    }

    private GazeMath() {
    }

    /** Whether the target lies inside the horizontal cone the eye is looking along. */
    public static boolean inCone(Vec3 eye, double directionRadians, double halfAngleRadians, Vec3 target) {
        double dx = target.x() - eye.x();
        double dz = target.z() - eye.z();
        if (dx * dx + dz * dz < 1.0E-6) {
            return true;
        }
        return MathUtil.angleDistance(Math.atan2(dz, dx), directionRadians) <= halfAngleRadians;
    }

    /** {@link #exposed(Vec3, double, double, Vec3, double, double, LineOfSight)} for a standing player. */
    public static boolean exposed(Vec3 eye, double directionRadians, double halfAngleRadians, Vec3 feet,
                                  LineOfSight sight) {
        return exposed(eye, directionRadians, halfAngleRadians, feet, 1.62, 1.8, sight);
    }

    /**
     * A player is exposed when inside the cone and either their head or their chest can be seen.
     * The samples follow the player's real pose ({@code eyeHeight}, {@code bodyHeight}): a
     * sneaking player is 1.5 blocks tall, so cover that hides them on screen also hides them here.
     * Only two rays per player are cast, and only for players inside the cone.
     */
    public static boolean exposed(Vec3 eye, double directionRadians, double halfAngleRadians, Vec3 feet,
                                  double eyeHeight, double bodyHeight, LineOfSight sight) {
        Vec3 chest = feet.add(0, bodyHeight * 0.55, 0);
        if (!inCone(eye, directionRadians, halfAngleRadians, chest)) {
            return false;
        }
        Vec3 head = feet.add(0, eyeHeight, 0);
        return sight.clear(eye, head) || sight.clear(eye, chest);
    }

    /** Linear interpolation of a duration between start and end values over the ramp. */
    public static int ramp(long elapsedTicks, int rampTicks, int start, int end) {
        double t = MathUtil.clamp(elapsedTicks / (double) Math.max(1, rampTicks), 0, 1);
        return (int) Math.round(MathUtil.lerp(start, end, t));
    }

    /** Polar angle (radians) pointing from the eye towards a point. */
    public static double angleTo(Vec3 eye, Vec3 target) {
        return Math.atan2(target.z() - eye.z(), target.x() - eye.x());
    }
}
