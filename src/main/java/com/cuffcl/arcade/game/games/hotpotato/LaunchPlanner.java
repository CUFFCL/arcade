package com.cuffcl.arcade.game.games.hotpotato;

import com.cuffcl.arcade.util.MathUtil;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Plans the radial launch at GO. Each player gets an evenly spaced direction and a distance that
 * never exceeds the measured safe floor radius in that direction, so nobody is thrown out.
 */
public final class LaunchPlanner {

    /** Ticks of horizontal travel that a launch roughly covers given Minecraft air drag. */
    static final double DRAG_DISTANCE_FACTOR = 9.0;
    /** Upward velocity of the launch hop. */
    public static final double LIFT = 0.42;
    /** Upper bound for horizontal launch speed (blocks/tick). */
    static final double MAX_SPEED = 1.0;

    /** One planned launch. */
    public record Launch(double angle, double radius, double speed) {
        public double vx() {
            return Math.cos(angle) * speed;
        }

        public double vz() {
            return Math.sin(angle) * speed;
        }
    }

    private LaunchPlanner() {
    }

    public static double speedFor(double radius) {
        return MathUtil.clamp(radius / DRAG_DISTANCE_FACTOR, 0, MAX_SPEED);
    }

    /**
     * @param safeRadius safe floor distance per sampled direction (index i covers angle 2*PI*i/n)
     */
    public static List<Launch> plan(int players, double maxRadius, double[] safeRadius, Random random) {
        List<Launch> out = new ArrayList<>(players);
        double offset = random.nextDouble() * MathUtil.TAU;
        int samples = safeRadius.length;
        for (int i = 0; i < players; i++) {
            double angle = offset + MathUtil.TAU * i / Math.max(1, players);
            double safe = maxRadius;
            if (samples > 0) {
                int index = Math.floorMod((int) Math.round(MathUtil.wrapRadians(angle) / MathUtil.TAU * samples), samples);
                safe = safeRadius[index] * 0.85;
            }
            double radius = Math.max(0, Math.min(maxRadius, safe));
            out.add(new Launch(angle, radius, speedFor(radius)));
        }
        return out;
    }
}
