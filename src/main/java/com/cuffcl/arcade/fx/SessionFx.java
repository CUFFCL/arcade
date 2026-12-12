package com.cuffcl.arcade.fx;

import java.util.Collection;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;

/**
 * Particle output for one session. Particles are sent per viewer (never broadcast to the world)
 * within a view range, cosmetic particles are scaled by each viewer's {@link EffectsProfile} and
 * everything is metered by a per-tick {@link ParticleBudget}.
 */
public final class SessionFx {

    private static final double VIEW_RANGE_SQUARED = 96 * 96;

    private final ParticleBudget budget;
    private final Supplier<Collection<Player>> viewers;
    private final Function<Player, EffectsProfile> profiles;
    private final LongSupplier clock;
    private final Location scratch = new Location(null, 0, 0, 0);

    public SessionFx(ParticleBudget budget, Supplier<Collection<Player>> viewers,
                     Function<Player, EffectsProfile> profiles, LongSupplier clock) {
        this.budget = budget;
        this.viewers = viewers;
        this.profiles = profiles;
        this.clock = clock;
    }

    public static Particle.DustOptions dust(Color color, float size) {
        return new Particle.DustOptions(color, size);
    }

    public ParticleBudget budget() {
        return budget;
    }

    /** Gameplay-critical particles (warnings, markers). Always delivered at full count. */
    public void critical(Particle particle, Location at, int count, double spread, double speed, Object data) {
        budget.requestCritical(clock.getAsLong(), count);
        send(particle, at, count, spread, spread, spread, speed, data, false);
    }

    /**
     * Important feedback (hits, pickups, state changes): never dropped by the budget, full count on
     * NORMAL and HIGH, halved (at least one particle) on LOW so the cue stays readable.
     */
    public void important(Particle particle, Location at, int count, double spread, double speed, Object data) {
        budget.requestCritical(clock.getAsLong(), count);
        for (Player viewer : viewers.get()) {
            if (!inRange(viewer, at)) {
                continue;
            }
            int n = profiles.apply(viewer) == EffectsProfile.LOW ? Math.max(1, count / 2) : count;
            spawn(viewer, particle, at, n, spread, spread, spread, speed, data);
        }
    }

    /**
     * Important feedback meant for one player only (their own score tick, their own cover
     * shaking): the same rules as {@link #important}, but sent to that player alone, so the cost
     * grows with the players involved, not with players times viewers.
     */
    public void personal(Player viewer, Particle particle, Location at, int count, double spread, double speed,
                         Object data) {
        if (viewer == null || !inRange(viewer, at)) {
            return;
        }
        int n = profiles.apply(viewer) == EffectsProfile.LOW ? Math.max(1, count / 2) : count;
        budget.requestCritical(clock.getAsLong(), n);
        spawn(viewer, particle, at, n, spread, spread, spread, speed, data);
    }

    /** Decorative particles. Scaled per viewer profile and dropped when over budget. */
    public void cosmetic(Particle particle, Location at, int count, double spread, double speed, Object data) {
        cosmetic(particle, at, count, spread, spread, spread, speed, data);
    }

    public void cosmetic(Particle particle, Location at, int count, double sx, double sy, double sz, double speed,
                         Object data) {
        int granted = budget.requestCosmetic(clock.getAsLong(), PerformanceGovernor.current().cosmetic(count));
        if (granted <= 0) {
            return;
        }
        send(particle, at, granted, sx, sy, sz, speed, data, true);
    }

    /** Ring of particles on the horizontal plane. */
    public void ring(Location center, double radius, int points, Particle particle, Object data, boolean critical) {
        int n = Math.max(3, points);
        if (critical) {
            budget.requestCritical(clock.getAsLong(), n);
        } else {
            n = budget.requestCosmetic(clock.getAsLong(), Math.max(3, PerformanceGovernor.current().cosmetic(n)));
            if (n < 3) {
                return;
            }
        }
        Location point = center.clone();
        for (Player viewer : viewers.get()) {
            if (!inRange(viewer, center)) {
                continue;
            }
            int perViewer = critical ? n : profiles.apply(viewer).scale(n, 0);
            if (perViewer < 3) {
                continue;
            }
            for (int i = 0; i < perViewer; i++) {
                double angle = Math.PI * 2 * i / perViewer;
                point.setX(center.getX() + Math.cos(angle) * radius);
                point.setZ(center.getZ() + Math.sin(angle) * radius);
                spawn(viewer, particle, point, 1, 0, 0, 0, 0, data);
            }
        }
    }

    /** Straight line of particles between two points. */
    public void line(Location from, Location to, double spacing, Particle particle, Object data, boolean critical) {
        double dx = to.getX() - from.getX();
        double dy = to.getY() - from.getY();
        double dz = to.getZ() - from.getZ();
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        int steps = (int) Math.max(1, Math.min(64, length / Math.max(0.1, spacing)));
        int granted = critical ? budget.requestCritical(clock.getAsLong(), steps)
                : budget.requestCosmetic(clock.getAsLong(), PerformanceGovernor.current().cosmetic(steps));
        if (granted <= 0) {
            return;
        }
        Location point = from.clone();
        for (Player viewer : viewers.get()) {
            if (!inRange(viewer, from)) {
                continue;
            }
            int n = critical ? granted : profiles.apply(viewer).scale(granted, 0);
            for (int i = 0; i <= n && n > 0; i++) {
                double t = i / (double) n;
                point.setX(from.getX() + dx * t);
                point.setY(from.getY() + dy * t);
                point.setZ(from.getZ() + dz * t);
                spawn(viewer, particle, point, 1, 0, 0, 0, 0, data);
            }
        }
    }

    private void send(Particle particle, Location at, int count, double sx, double sy, double sz, double speed,
                      Object data, boolean cosmetic) {
        for (Player viewer : viewers.get()) {
            if (!inRange(viewer, at)) {
                continue;
            }
            int n = cosmetic ? profiles.apply(viewer).scale(count, 0) : count;
            if (n > 0) {
                spawn(viewer, particle, at, n, sx, sy, sz, speed, data);
            }
        }
    }

    private boolean inRange(Player viewer, Location at) {
        if (!viewer.getWorld().equals(at.getWorld())) {
            return false;
        }
        Location loc = viewer.getLocation(scratch);
        double dx = loc.getX() - at.getX();
        double dy = loc.getY() - at.getY();
        double dz = loc.getZ() - at.getZ();
        return dx * dx + dy * dy + dz * dz <= VIEW_RANGE_SQUARED;
    }

    private static void spawn(Player viewer, Particle particle, Location at, int count, double sx, double sy, double sz,
                              double speed, Object data) {
        if (data == null) {
            viewer.spawnParticle(particle, at.getX(), at.getY(), at.getZ(), count, sx, sy, sz, speed);
        } else {
            viewer.spawnParticle(particle, at.getX(), at.getY(), at.getZ(), count, sx, sy, sz, speed, data);
        }
    }
}
