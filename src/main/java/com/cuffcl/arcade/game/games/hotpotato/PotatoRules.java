package com.cuffcl.arcade.game.games.hotpotato;

import com.cuffcl.arcade.util.MathUtil;
import com.cuffcl.arcade.util.Ticks;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Pure Hot Potato rules: how many potatoes, how long a round lasts, who may pass to whom.
 * Holds the holder state but no server objects, so it is fully unit testable.
 */
public final class PotatoRules {

    /** Why a pass was refused. */
    public enum PassResult { PASSED, NOT_HOLDER, TARGET_HOLDS, TARGET_NOT_ALIVE, ANTI_RETURN }

    private final HotPotatoTuning tuning;
    private final Set<UUID> holders = new HashSet<>();
    /** holder -> player they may not pass back to. */
    private final Map<UUID, UUID> blockedReturn = new HashMap<>();
    /** holder -> tick until which the return block applies. */
    private final Map<UUID, Long> blockedUntil = new HashMap<>();
    private final Set<UUID> previousHolders = new HashSet<>();

    public PotatoRules(HotPotatoTuning tuning) {
        this.tuning = tuning;
    }

    /** Number of potatoes for a round, never an unreasonable share of the living players. */
    public static int potatoCount(int alive, int round, boolean overtime, HotPotatoTuning t) {
        if (alive <= 2) {
            return alive <= 1 ? 0 : 1;
        }
        int perPotato = overtime ? t.overtimePlayersPerPotato() : t.playersPerPotato();
        int target = Math.max(1, (int) Math.round(alive / (double) perPotato));
        int cap = Math.max(1, (int) Math.floor(alive * t.maxHolderFraction()));
        int ramp = overtime ? Integer.MAX_VALUE : 1 + Math.max(0, round - 1) / t.potatoRampRounds();
        return Math.max(1, Math.min(alive - 1, Math.min(target, Math.min(cap, ramp))));
    }

    /** Round length in ticks for the current alive count and phase. */
    public static int roundTicks(int alive, boolean suddenDeath, boolean overtime, HotPotatoTuning t) {
        if (suddenDeath) {
            return t.suddenDeathRoundSeconds() * Ticks.PER_SECOND;
        }
        if (overtime) {
            return t.overtimeRoundSeconds() * Ticks.PER_SECOND;
        }
        double seconds = MathUtil.clamp(t.roundSecondsBase() + alive * t.roundSecondsPerPlayer(),
                t.roundSecondsMin(), t.roundSecondsMax());
        return (int) Math.round(seconds * Ticks.PER_SECOND);
    }

    /**
     * Picks the new holders for a round, preferring players who did not hold a potato in the
     * previous round so the same player is not targeted over and over.
     */
    public List<UUID> startRound(Collection<UUID> alive, int count, Random random) {
        holders.clear();
        blockedReturn.clear();
        blockedUntil.clear();
        List<UUID> fresh = new ArrayList<>();
        List<UUID> repeat = new ArrayList<>();
        for (UUID id : alive) {
            (previousHolders.contains(id) ? repeat : fresh).add(id);
        }
        Collections.shuffle(fresh, random);
        Collections.shuffle(repeat, random);
        List<UUID> order = new ArrayList<>(fresh);
        order.addAll(repeat);
        List<UUID> chosen = new ArrayList<>(order.subList(0, Math.min(count, order.size())));
        holders.addAll(chosen);
        previousHolders.clear();
        previousHolders.addAll(chosen);
        return chosen;
    }

    public boolean holds(UUID id) {
        return holders.contains(id);
    }

    public Set<UUID> holders() {
        return Collections.unmodifiableSet(holders);
    }

    public PassResult canPass(UUID from, UUID to, boolean targetAlive, long now) {
        if (!holders.contains(from)) {
            return PassResult.NOT_HOLDER;
        }
        if (!targetAlive) {
            return PassResult.TARGET_NOT_ALIVE;
        }
        if (holders.contains(to)) {
            return PassResult.TARGET_HOLDS;
        }
        UUID blocked = blockedReturn.get(from);
        if (to.equals(blocked) && now < blockedUntil.getOrDefault(from, 0L)) {
            return PassResult.ANTI_RETURN;
        }
        return PassResult.PASSED;
    }

    /** Performs a pass if allowed; the receiver may not pass straight back for a while. */
    public PassResult pass(UUID from, UUID to, boolean targetAlive, long now, int antiReturnTicks) {
        PassResult result = canPass(from, to, targetAlive, now);
        if (result != PassResult.PASSED) {
            return result;
        }
        holders.remove(from);
        holders.add(to);
        blockedReturn.remove(from);
        blockedUntil.remove(from);
        blockedReturn.put(to, from);
        blockedUntil.put(to, now + antiReturnTicks);
        previousHolders.add(to);
        return PassResult.PASSED;
    }

    /** A holder left or was eliminated early: hand the potato to a random non-holder. */
    public UUID reassign(UUID leaver, Collection<UUID> alive, Random random) {
        if (!holders.remove(leaver)) {
            return null;
        }
        List<UUID> candidates = new ArrayList<>();
        for (UUID id : alive) {
            if (!holders.contains(id) && !id.equals(leaver)) {
                candidates.add(id);
            }
        }
        if (candidates.isEmpty()) {
            return null;
        }
        UUID next = candidates.get(random.nextInt(candidates.size()));
        holders.add(next);
        return next;
    }

    /** Ends the round: every current holder explodes. */
    public List<UUID> explode() {
        List<UUID> exploded = new ArrayList<>(holders);
        holders.clear();
        blockedReturn.clear();
        blockedUntil.clear();
        return exploded;
    }

    public HotPotatoTuning tuning() {
        return tuning;
    }
}
