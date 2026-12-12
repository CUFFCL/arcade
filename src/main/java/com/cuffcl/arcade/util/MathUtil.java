package com.cuffcl.arcade.util;

/** Small allocation-free math helpers shared by game rule engines. */
public final class MathUtil {

    public static final double TAU = Math.PI * 2.0;

    private MathUtil() {
    }

    /**
     * Whether a point lies on a flat square disc ({@code Transforms.flat}) centred at
     * {@code (cx, cz)} that reaches {@code halfSize} along each axis. Zones drawn this way are
     * judged by the same square, so standing on the visible glass, corners included, is inside.
     */
    public static boolean onSquareDisc(double x, double z, double cx, double cz, double halfSize) {
        return Math.abs(x - cx) <= halfSize && Math.abs(z - cz) <= halfSize;
    }

    public static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    public static long clamp(long value, long min, long max) {
        return Math.max(min, Math.min(max, value));
    }

    public static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    public static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    /** Wraps an angle to the range (-PI, PI]. */
    public static double wrapRadians(double angle) {
        double a = angle % TAU;
        if (a <= -Math.PI) {
            a += TAU;
        } else if (a > Math.PI) {
            a -= TAU;
        }
        return a;
    }

    /** Wraps an angle in degrees to the range (-180, 180]. */
    public static double wrapDegrees(double angle) {
        double a = angle % 360.0;
        if (a <= -180.0) {
            a += 360.0;
        } else if (a > 180.0) {
            a -= 360.0;
        }
        return a;
    }

    /** Absolute smallest difference between two angles in radians, in [0, PI]. */
    public static double angleDistance(double a, double b) {
        return Math.abs(wrapRadians(a - b));
    }

    /**
     * Converts a Minecraft yaw (degrees, 0 = +Z, 90 = -X) into a horizontal direction vector.
     */
    public static Vec3 yawToDirection(double yawDegrees) {
        double rad = Math.toRadians(yawDegrees);
        return new Vec3(-Math.sin(rad), 0, Math.cos(rad));
    }

    /** Minecraft yaw (degrees) that faces from {@code from} towards {@code to}. */
    public static double yawTowards(Vec3 from, Vec3 to) {
        double dx = to.x() - from.x();
        double dz = to.z() - from.z();
        return Math.toDegrees(Math.atan2(-dx, dz));
    }

    /** Minecraft pitch (degrees, negative is up) that faces from {@code from} towards {@code to}. */
    public static double pitchTowards(Vec3 from, Vec3 to) {
        double dx = to.x() - from.x();
        double dy = to.y() - from.y();
        double dz = to.z() - from.z();
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        return Math.toDegrees(-Math.atan2(dy, horizontal));
    }
}
