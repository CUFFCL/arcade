package com.cuffcl.arcade.game.games.corecollapse;

/**
 * A ring that expands (or contracts) linearly from {@code startRadius} to {@code endRadius}.
 * Collision is swept between consecutive ticks so fast waves never tunnel through players, and is
 * evaluated against the wave as it was {@code lagTicks} ago to compensate latency.
 *
 * @param startTick   tick at which the ring is at {@code startRadius}
 * @param speed       radial speed in blocks per tick (always positive)
 * @param height      players whose feet are at least this high above the floor jump over it
 * @param thickness   radial thickness of the ring
 */
public record Shockwave(long startTick, double startRadius, double endRadius, double speed, double height,
                        double thickness) {

    public Shockwave {
        if (speed <= 0) {
            throw new IllegalArgumentException("speed must be positive");
        }
    }

    public boolean outward() {
        return endRadius >= startRadius;
    }

    public long durationTicks() {
        return (long) Math.ceil(Math.abs(endRadius - startRadius) / speed);
    }

    public long endTick() {
        return startTick + durationTicks();
    }

    public boolean isFinished(long tick) {
        return tick > endTick() + 1;
    }

    /** Radius at a tick, clamped to the wave's range. */
    public double radiusAt(long tick) {
        long t = Math.max(startTick, Math.min(endTick(), tick));
        double travelled = (t - startTick) * speed;
        return outward() ? Math.min(endRadius, startRadius + travelled) : Math.max(endRadius, startRadius - travelled);
    }

    /** Tick at which the wave passes the given radius, or -1 if it never does. */
    public long crossingTick(double radius) {
        double lo = Math.min(startRadius, endRadius);
        double hi = Math.max(startRadius, endRadius);
        if (radius < lo || radius > hi) {
            return -1;
        }
        return startTick + Math.round(Math.abs(radius - startRadius) / speed);
    }

    /**
     * @param distance     horizontal distance of the player from the core
     * @param feetHeight   height of the player's feet above the floor
     * @param tick         current tick
     * @param lagTicks     latency compensation
     * @param playerRadius half width of the player hitbox
     */
    public boolean hits(double distance, double feetHeight, long tick, int lagTicks, double playerRadius) {
        long t1 = tick - lagTicks;
        long t0 = t1 - 1;
        if (t1 < startTick || t0 > endTick()) {
            return false;
        }
        if (feetHeight >= height) {
            return false;
        }
        double r0 = radiusAt(t0);
        double r1 = radiusAt(t1);
        double half = thickness / 2 + playerRadius;
        return distance >= Math.min(r0, r1) - half && distance <= Math.max(r0, r1) + half;
    }
}
