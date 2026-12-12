package com.cuffcl.arcade.arena.selection;

import com.cuffcl.arcade.arena.ArenaSize;
import com.cuffcl.arcade.scheduler.GameSelector;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.random.RandomGenerator;

/**
 * Chooses an arena for a player count. Pure, so every threshold and fallback can be tested without a
 * server. An arena's maximum is a hard limit under every setting: an arena never takes more players
 * than it can hold.
 */
public final class ArenaSelector {

    /** An arena that is free and valid, with its capacity already resolved. */
    public record Candidate(String id, ArenaSize size, int minPlayers, int maxPlayers, int recommendedPlayers, double weight) { }

    /** How good a match the chosen arena is. */
    public enum Fit {
        /** The capacity fits and it is the size category the player count asks for. */
        EXACT,
        /** The capacity fits; it is another size or an unsized arena. */
        CAPACITY,
        /** It can hold everyone, but has fewer players than its minimum (BEST_COMPATIBLE only). */
        UNDERFILLED
    }

    /** The outcome: the arena or none, the size asked for, and why every other arena was left out. */
    public record Result(Optional<String> arenaId, Fit fit, ArenaSize preferredSize, Map<String, String> rejected) {
        public boolean found() {
            return arenaId.isPresent();
        }
    }

    private ArenaSelector() {
    }

    /**
     * @param candidates arenas that are free and valid
     * @param players    participants at the lock-in
     * @param history    arenas recently played for this game, most recent first
     */
    public static Result select(List<Candidate> candidates, int players, SelectionRules rules, List<String> history,
                                RandomGenerator random) {
        ArenaSize preferred = rules.preferredSize(players);
        Map<String, String> rejected = new LinkedHashMap<>();
        List<Candidate> fits = new ArrayList<>();
        List<Candidate> underfilled = new ArrayList<>();
        for (Candidate c : candidates) {
            if (players > c.maxPlayers()) {
                rejected.put(c.id(), "holds at most " + c.maxPlayers() + " players");
            } else if (players < c.minPlayers()) {
                underfilled.add(c);
            } else {
                fits.add(c);
            }
        }
        List<Candidate> pool;
        Fit fit;
        if (!fits.isEmpty()) {
            if (rules.strategy() == SelectionRules.Strategy.CAPACITY_ONLY) {
                pool = fits;
                fit = fits.stream().allMatch(c -> c.size() == preferred) ? Fit.EXACT : Fit.CAPACITY;
            } else {
                pool = nearestSize(fits, preferred);
                fit = pool.get(0).size() == preferred ? Fit.EXACT : Fit.CAPACITY;
            }
            for (Candidate c : underfilled) {
                rejected.put(c.id(), "is for at least " + c.minPlayers() + " players, a better fit exists");
            }
        } else if (!underfilled.isEmpty() && rules.missingSizePolicy() == SelectionRules.MissingSizePolicy.BEST_COMPATIBLE) {
            // the arenas closest to being full enough
            int lowest = underfilled.stream().mapToInt(Candidate::minPlayers).min().orElseThrow();
            pool = underfilled.stream().filter(c -> c.minPlayers() == lowest).toList();
            fit = Fit.UNDERFILLED;
        } else {
            for (Candidate c : underfilled) {
                rejected.put(c.id(), "is for at least " + c.minPlayers() + " players");
            }
            return new Result(Optional.empty(), null, preferred, rejected);
        }
        Map<String, Double> weights = new LinkedHashMap<>();
        for (Candidate c : pool) {
            weights.put(c.id(), c.weight() * closeness(c, players));
        }
        Optional<String> chosen = GameSelector.select(weights, rules.avoidRepeat() ? history : List.of(),
                rules.avoidRepeat() ? rules.repeatPenalty() : 1.0, random);
        for (Candidate c : pool) {
            if (chosen.isEmpty() || !c.id().equals(chosen.get())) {
                rejected.putIfAbsent(c.id(), "also suitable, not picked this time");
            }
        }
        return new Result(chosen, chosen.isPresent() ? fit : null, preferred, rejected);
    }

    private static List<Candidate> nearestSize(List<Candidate> fits, ArenaSize preferred) {
        int nearest = fits.stream().mapToInt(c -> c.size().distanceTo(preferred)).min().orElseThrow();
        return fits.stream().filter(c -> c.size().distanceTo(preferred) == nearest).toList();
    }

    /** An arena close to its recommended count is more likely; one with no recommendation is unaffected. */
    private static double closeness(Candidate c, int players) {
        if (c.recommendedPlayers() <= 0) {
            return 1.0;
        }
        return 1.0 / (1.0 + (double) Math.abs(players - c.recommendedPlayers()) / c.recommendedPlayers());
    }
}
