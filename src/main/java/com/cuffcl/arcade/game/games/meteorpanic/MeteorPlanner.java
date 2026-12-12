package com.cuffcl.arcade.game.games.meteorpanic;

import com.cuffcl.arcade.util.MathUtil;
import com.cuffcl.arcade.util.Vec3;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Pure meteor scheduling. Plans strikes that never cover too much of the floor at once, keeps
 * strikes apart and guarantees, for extinction events, that every player can walk to a safe zone
 * before the warning runs out.
 */
public final class MeteorPlanner {

    /** A planned impact. */
    public record Strike(double x, double z, double radius, long impactTick) {
        public boolean covers(double px, double pz, double margin) {
            double dx = px - x;
            double dz = pz - z;
            double r = Math.max(0, radius - margin);
            return dx * dx + dz * dz <= r * r;
        }
    }

    private MeteorPlanner() {
    }

    public static int meteorsPerWave(long seconds, int alive, MeteorTuning t, Random random) {
        int min;
        int max;
        if (seconds < t.earlySeconds()) {
            min = 1;
            max = 2;
        } else if (seconds < t.middleSeconds()) {
            min = 3;
            max = 5;
        } else {
            min = 5;
            max = 7;
        }
        int bonus = alive >= 16 ? 2 : alive >= 8 ? 1 : 0;
        return min + random.nextInt(max - min + 1) + bonus;
    }

    public static int warningTicks(long seconds, MeteorTuning t) {
        double progress = MathUtil.clamp(seconds / (double) t.middleSeconds(), 0, 1);
        return (int) Math.round(MathUtil.lerp(t.warningStartTicks(), t.warningMinTicks(), progress));
    }

    public static double radius(long seconds, MeteorTuning t) {
        double progress = MathUtil.clamp(seconds / (double) t.middleSeconds(), 0, 1);
        return MathUtil.lerp(t.radiusStart(), t.radiusLate(), progress);
    }

    public static long intervalTicks(long seconds, MeteorTuning t) {
        double progress = MathUtil.clamp(seconds / (double) t.middleSeconds(), 0, 1);
        return Math.round(MathUtil.lerp(t.intervalStartSeconds(), t.intervalMinSeconds(), progress) * 20);
    }

    /**
     * Strikes for this floor. The numbers were tuned on a floor of about 25 by 25 blocks; a larger floor
     * gets proportionally more, or the same wave would threaten a fraction of it. {@link #planWave} still
     * keeps the covered share under the configured limit, so a small floor is unaffected.
     */
    public static int scaledToFloor(int strikes, int floorBlocks) {
        return (int) Math.round(strikes * Math.max(1.0, floorBlocks / REFERENCE_FLOOR_BLOCKS));
    }

    private static final double REFERENCE_FLOOR_BLOCKS = 625;

    /**
     * Plans a wave. Part of the strikes target living players (so standing still is never safe),
     * the rest land on random floor. Strikes keep their distance from each other and the total
     * covered area stays under {@code maxCoverage} of the floor.
     */
    public static List<Strike> planWave(long impactTick, List<Vec3> floor, List<Vec3> players, int count,
                                        double radius, MeteorTuning t, Random random) {
        List<Strike> strikes = new ArrayList<>();
        if (floor.isEmpty()) {
            return strikes;
        }
        double strikeArea = Math.PI * radius * radius;
        int maxByCoverage = (int) Math.max(1, Math.floor(t.maxCoverage() * floor.size() / strikeArea));
        int target = Math.min(count, maxByCoverage);
        double minSpacing = radius * 1.6;
        int attempts = 0;
        while (strikes.size() < target && attempts++ < target * 30) {
            Vec3 spot;
            if (!players.isEmpty() && random.nextDouble() < t.targetedFraction()) {
                Vec3 p = players.get(random.nextInt(players.size()));
                spot = nearestFloor(floor, p.x() + (random.nextDouble() - 0.5) * 2, p.z() + (random.nextDouble() - 0.5) * 2);
            } else {
                spot = floor.get(random.nextInt(floor.size()));
            }
            boolean clear = true;
            for (Strike s : strikes) {
                double dx = s.x() - spot.x();
                double dz = s.z() - spot.z();
                if (dx * dx + dz * dz < minSpacing * minSpacing) {
                    clear = false;
                    break;
                }
            }
            if (clear) {
                strikes.add(new Strike(spot.x(), spot.z(), radius, impactTick));
            }
        }
        return strikes;
    }

    static Vec3 nearestFloor(List<Vec3> floor, double x, double z) {
        Vec3 best = floor.get(0);
        double bestDist = Double.MAX_VALUE;
        for (Vec3 f : floor) {
            double dx = f.x() - x;
            double dz = f.z() - z;
            double d = dx * dx + dz * dz;
            if (d < bestDist) {
                bestDist = d;
                best = f;
            }
        }
        return best;
    }

    /** Whether a player at (x, z) can walk out of every strike before impact. */
    public static boolean escapable(double x, double z, List<Strike> strikes, long ticksLeft) {
        double reach = ticksLeft * MeteorTuning.WALK_SPEED;
        for (Strike s : strikes) {
            double dx = x - s.x();
            double dz = z - s.z();
            double distanceToEdge = s.radius() - Math.sqrt(dx * dx + dz * dz);
            if (distanceToEdge > reach) {
                return false;
            }
        }
        return true;
    }

    /**
     * Chooses safe zones for an extinction event such that every player can reach one in time.
     * Zones are spread apart; if no placement is reachable for everyone, the zone nearest to each
     * unreachable player is added (so the event can never be unwinnable).
     */
    public static List<Vec3> safeZones(List<Vec3> floor, List<Vec3> players, int count, double zoneRadius,
                                       long warningTicks, Random random) {
        List<Vec3> zones = new ArrayList<>();
        if (floor.isEmpty()) {
            return zones;
        }
        double spacing = zoneRadius * 3;
        int attempts = 0;
        while (zones.size() < count && attempts++ < count * 40) {
            Vec3 candidate = floor.get(random.nextInt(floor.size()));
            boolean spaced = true;
            for (Vec3 z : zones) {
                if (z.horizontalDistanceSquared(candidate) < spacing * spacing) {
                    spaced = false;
                    break;
                }
            }
            if (spaced) {
                zones.add(candidate);
            }
        }
        double reach = warningTicks * MeteorTuning.WALK_SPEED + zoneRadius;
        for (Vec3 p : players) {
            boolean reachable = false;
            for (Vec3 z : zones) {
                if (z.horizontalDistanceSquared(p) <= reach * reach) {
                    reachable = true;
                    break;
                }
            }
            if (!reachable) {
                zones.add(nearestFloor(floor, p.x(), p.z()));
            }
        }
        return zones;
    }

    /** Whether a point is on one of the extinction safe zones, drawn as square glass discs. */
    public static boolean inAnyZone(double x, double z, List<Vec3> zones, double radius) {
        for (Vec3 zone : zones) {
            if (MathUtil.onSquareDisc(x, z, zone.x(), zone.z(), radius)) {
                return true;
            }
        }
        return false;
    }
}
