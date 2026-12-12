package com.cuffcl.arcade.game.games.timebomb;

import com.cuffcl.arcade.util.MathUtil;
import com.cuffcl.arcade.util.Ticks;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Pure personal-timer model. Time stealing is zero-sum and rate limited per attacker and per
 * pair, so two players cannot farm time from each other; timers are capped so hoarding is
 * bounded too.
 */
public final class TimeBombClock {

    /** Result of a steal attempt. */
    public enum StealResult { STOLEN, ATTACKER_COOLDOWN, PAIR_COOLDOWN, NOTHING_TO_STEAL, DISABLED }

    private final TimeBombTuning tuning;
    private final Map<UUID, Double> remaining = new HashMap<>();
    private final Map<UUID, Long> attackerReady = new HashMap<>();
    private final Map<String, Long> pairReady = new HashMap<>();

    public TimeBombClock(TimeBombTuning tuning) {
        this.tuning = tuning;
    }

    public void join(UUID player) {
        remaining.put(player, tuning.startSeconds() * Ticks.PER_SECOND);
    }

    public void remove(UUID player) {
        remaining.remove(player);
    }

    public double remaining(UUID player) {
        return remaining.getOrDefault(player, 0.0);
    }

    public Map<UUID, Double> all() {
        return Map.copyOf(remaining);
    }

    private double cap() {
        return tuning.maxSeconds() * Ticks.PER_SECOND;
    }

    public void add(UUID player, double ticks) {
        remaining.computeIfPresent(player, (k, v) -> Math.min(cap(), v + ticks));
    }

    /**
     * Drains every timer by one tick times the rate (extra multiplier inside hazards) and
     * returns the players whose time ran out.
     */
    public List<UUID> drain(double rate, Set<UUID> inHazard, double hazardMultiplier) {
        List<UUID> expired = new ArrayList<>();
        for (Map.Entry<UUID, Double> e : remaining.entrySet()) {
            double amount = rate * (inHazard.contains(e.getKey()) ? hazardMultiplier : 1.0);
            double next = e.getValue() - amount;
            e.setValue(Math.max(0, next));
            if (next <= 0) {
                expired.add(e.getKey());
            }
        }
        return expired;
    }

    private static String pair(UUID a, UUID b) {
        return a.compareTo(b) < 0 ? a + ":" + b : b + ":" + a;
    }

    public StealResult steal(UUID attacker, UUID victim, long now) {
        if (tuning.stealSeconds() <= 0) {
            return StealResult.DISABLED;
        }
        if (now < attackerReady.getOrDefault(attacker, 0L)) {
            return StealResult.ATTACKER_COOLDOWN;
        }
        String key = pair(attacker, victim);
        if (now < pairReady.getOrDefault(key, 0L)) {
            return StealResult.PAIR_COOLDOWN;
        }
        double victimTime = remaining(victim);
        double amount = Math.min(tuning.stealSeconds() * Ticks.PER_SECOND, Math.max(0, victimTime - 1));
        if (amount <= 0 || !remaining.containsKey(attacker)) {
            return StealResult.NOTHING_TO_STEAL;
        }
        double attackerRoom = cap() - remaining(attacker);
        amount = Math.min(amount, Math.max(0, attackerRoom));
        if (amount <= 0) {
            return StealResult.NOTHING_TO_STEAL;
        }
        remaining.put(victim, victimTime - amount);
        remaining.put(attacker, remaining(attacker) + amount);
        attackerReady.put(attacker, now + tuning.attackerCooldownTicks());
        pairReady.put(key, now + tuning.pairCooldownTicks());
        return StealResult.STOLEN;
    }

    /** Total time in the system, used to verify stealing is zero-sum. */
    public double total(Collection<UUID> players) {
        double sum = 0;
        for (UUID id : players) {
            sum += remaining(id);
        }
        return sum;
    }

    public static double drainRate(long gameTicks, boolean overtime, long overtimeTicks, TimeBombTuning t) {
        if (overtime) {
            double steps = Math.floor(overtimeTicks / 200.0);
            return Math.min(t.overtimeDrainMax(), t.overtimeDrainStart() + steps * t.overtimeDrainStep());
        }
        double progress = MathUtil.clamp(gameTicks / (t.drainRampSeconds() * 20.0), 0, 1);
        return MathUtil.lerp(1.0, t.drainLateMultiplier(), progress);
    }

    public static int fragmentLifetime(long gameTicks, TimeBombTuning t) {
        double progress = MathUtil.clamp(gameTicks / (t.drainRampSeconds() * 20.0), 0, 1);
        return (int) Math.round(MathUtil.lerp(t.fragmentLifetimeStartTicks(), t.fragmentLifetimeEndTicks(), progress));
    }

    public static int fragmentInterval(long gameTicks, TimeBombTuning t) {
        double progress = MathUtil.clamp(gameTicks / (t.drainRampSeconds() * 20.0), 0, 1);
        return (int) Math.round(MathUtil.lerp(t.fragmentIntervalStartTicks(), t.fragmentIntervalEndTicks(), progress));
    }

    public static int maxFragments(int alive) {
        return MathUtil.clamp(alive / 2 + 1, 2, 8);
    }
}
