package com.cuffcl.arcade.game.games.beaconblitz;

import com.cuffcl.arcade.util.MathUtil;
import com.cuffcl.arcade.util.Vec3;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Pure Beacon Blitz scoring, contest and overtime capture rules.
 *
 * <p>Shared scoring: the beacon pays one point per second in total, split equally between everyone
 * standing in it (1 player: 1.0/s, 2 players: 0.5/s each, 4 players: 0.25/s each). Scores are kept
 * as exact integer units ({@link #UNITS_PER_POINT}): one tick's payout divides without remainder for
 * up to 16 players in the zone, so nobody loses precision to rounding and equal play gives exactly
 * equal scores (ties stay ties).
 */
public final class BeaconRules {

    /** Score units per point: 20 ticks x lcm(1..16). */
    public static final long UNITS_PER_POINT = 20L * 720_720L;
    private static final long UNITS_PER_TICK = UNITS_PER_POINT / 20;

    public enum Control { EMPTY, CONTROLLED, CONTESTED }

    /** Result of evaluating who stands on the beacon. */
    public record Status(Control control, UUID owner, int inside) { }

    private final BeaconTuning tuning;
    private final Map<UUID, Long> scores = new HashMap<>();
    private UUID capturer;
    private int captureTicks;

    public BeaconRules(BeaconTuning tuning) {
        this.tuning = tuning;
    }

    public static int targetScore(int players, BeaconTuning t) {
        return MathUtil.clamp((int) Math.round(t.targetScoreBase() + players * t.targetScorePerPlayer()),
                t.targetScoreBase(), Math.max(t.targetScoreBase(), t.targetScoreMax()));
    }

    public static boolean inside(Vec3 player, Vec3 beacon, double radius, double height) {
        return player.horizontalDistanceSquared(beacon) <= radius * radius
                && Math.abs(player.y() - beacon.y()) <= height;
    }

    public static Status evaluate(Collection<UUID> inside) {
        if (inside.isEmpty()) {
            return new Status(Control.EMPTY, null, 0);
        }
        if (inside.size() == 1) {
            return new Status(Control.CONTROLLED, inside.iterator().next(), 1);
        }
        return new Status(Control.CONTESTED, null, inside.size());
    }

    /** Awards one tick of the beacon's payout; returns the players who scored. */
    public List<UUID> awardTick(Collection<UUID> inside) {
        return award(inside, UNITS_PER_TICK);
    }

    /** Awards one whole second of the beacon's payout; returns the players who scored. */
    public List<UUID> awardSecond(Collection<UUID> inside) {
        return award(inside, UNITS_PER_POINT);
    }

    private List<UUID> award(Collection<UUID> inside, long pot) {
        Set<UUID> unique = new LinkedHashSet<>(inside);
        Status status = evaluate(unique);
        List<UUID> scored = new ArrayList<>();
        if (status.control() == Control.CONTROLLED) {
            scored.add(status.owner());
        } else if (status.control() == Control.CONTESTED && tuning.contestedScores()) {
            scored.addAll(unique);
        }
        if (scored.isEmpty()) {
            return scored;
        }
        long share = pot / scored.size();
        for (UUID id : scored) {
            scores.merge(id, share, Long::sum);
        }
        return scored;
    }

    /** Points per second each player in the zone earns right now. */
    public double ratePerPlayer(int inside) {
        if (inside <= 0 || inside > 1 && !tuning.contestedScores()) {
            return 0;
        }
        return 1.0 / inside;
    }

    /** Score in points (fractional). */
    public double score(UUID id) {
        return scores.getOrDefault(id, 0L) / (double) UNITS_PER_POINT;
    }

    /** Exact score units, for comparisons. */
    public long scoreUnits(UUID id) {
        return scores.getOrDefault(id, 0L);
    }

    /** Score formatted for the scoreboard: one decimal, without a trailing ".0". */
    public static String format(double points) {
        double tenths = Math.floor(points * 10 + 1.0E-9) / 10;
        return tenths == Math.floor(tenths) ? Long.toString((long) tenths)
                : String.format(Locale.ROOT, "%.1f", tenths);
    }

    public Map<UUID, Double> scores() {
        Map<UUID, Double> out = new HashMap<>();
        scores.forEach((id, units) -> out.put(id, units / (double) UNITS_PER_POINT));
        return Map.copyOf(out);
    }

    /** Players ordered by score, best first. */
    public List<UUID> ranking(Collection<UUID> players) {
        List<UUID> list = new ArrayList<>(players);
        list.sort(Comparator.comparingLong((UUID id) -> scoreUnits(id)).reversed());
        return list;
    }

    /**
     * The sole leader once they reached {@code target}, or null. When contested time scores, two
     * players can reach the target in the same second; a shared top score is not a win (play goes
     * on until one of them leads) rather than a pick that depends on map order.
     */
    public UUID leaderAtLeast(int target) {
        UUID best = null;
        long bestScore = -1;
        boolean shared = false;
        for (Map.Entry<UUID, Long> e : scores.entrySet()) {
            if (e.getValue() > bestScore) {
                best = e.getKey();
                bestScore = e.getValue();
                shared = false;
            } else if (e.getValue() == bestScore) {
                shared = true;
            }
        }
        return bestScore >= target * UNITS_PER_POINT && !shared ? best : null;
    }

    /**
     * One tick of the golden beacon. Control must be uncontested and continuous; any contest or
     * leaving resets the progress. Returns the winner once the capture completes.
     */
    public UUID tickOvertime(Collection<UUID> inside, int requiredTicks) {
        Status status = evaluate(inside);
        if (status.control() != Control.CONTROLLED) {
            capturer = null;
            captureTicks = 0;
            return null;
        }
        if (!status.owner().equals(capturer)) {
            capturer = status.owner();
            captureTicks = 0;
        }
        captureTicks++;
        return captureTicks >= requiredTicks ? capturer : null;
    }

    public UUID capturer() {
        return capturer;
    }

    public int captureTicks() {
        return captureTicks;
    }

    public static int nextIndex(int current, int count, Random random) {
        if (count <= 1) {
            return 0;
        }
        int next = random.nextInt(count - 1);
        return next >= current ? next + 1 : next;
    }
}
