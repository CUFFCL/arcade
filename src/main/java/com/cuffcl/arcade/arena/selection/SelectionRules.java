package com.cuffcl.arcade.arena.selection;

import com.cuffcl.arcade.arena.ArenaSize;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * How one game chooses its arena: the global {@code arena-selection} settings of {@code config.yml}
 * with the game's own overrides from {@code games.yml} applied.
 *
 * @param enabled            false: an arena is picked when the queue opens and kept, as before sizes existed
 * @param missingSizePolicy  what to do when no arena's minimum is met
 * @param strategy           whether the size category counts, or only the capacity
 * @param avoidRepeat        do not pick the last played arena again while another suitable one exists
 * @param allowManualOverride whether staff may name the arena of an event
 * @param historySize        how many recent arenas per game are remembered
 * @param repeatPenalty      weight multiplier in [0, 1] for recently played arenas
 * @param announce           tell players which arena was chosen when the queue closes
 * @param ranges             the player counts each size category stands for
 */
public record SelectionRules(boolean enabled, MissingSizePolicy missingSizePolicy, Strategy strategy,
                             boolean avoidRepeat, boolean allowManualOverride, int historySize, double repeatPenalty,
                             boolean announce, Map<ArenaSize, Range> ranges) {

    /** What to do when an arena could hold the players but its minimum is not met. */
    public enum MissingSizePolicy {
        /** Use the closest arena that can hold everyone. The maximum capacity is never ignored. */
        BEST_COMPATIBLE,
        /** Only arenas whose whole capacity range fits; otherwise the event does not start. */
        STRICT
    }

    /** What decides among arenas that can hold the players. */
    public enum Strategy {
        /** Arenas of the size category that fits the player count first, then the nearest size. */
        CAPACITY_AND_SIZE,
        /** Every arena whose capacity fits is equally suitable; only weights and history differ. */
        CAPACITY_ONLY
    }

    /** An inclusive player count range. */
    public record Range(int min, int max) {
        public boolean contains(int players) {
            return players >= min && players <= max;
        }
    }

    public SelectionRules {
        Map<ArenaSize, Range> copy = new EnumMap<>(defaultRanges());
        copy.putAll(ranges);
        ranges = Collections.unmodifiableMap(copy);
    }

    public static Map<ArenaSize, Range> defaultRanges() {
        Map<ArenaSize, Range> out = new EnumMap<>(ArenaSize.class);
        out.put(ArenaSize.SMALL, new Range(2, 6));
        out.put(ArenaSize.MEDIUM, new Range(7, 14));
        out.put(ArenaSize.LARGE, new Range(15, 30));
        return out;
    }

    public static SelectionRules defaults() {
        return new SelectionRules(true, MissingSizePolicy.BEST_COMPATIBLE, Strategy.CAPACITY_AND_SIZE, true, true, 3,
                0.25, true, defaultRanges());
    }

    /**
     * The size category a player count asks for: the one whose range holds it, else the nearest range
     * (below the smallest range the smallest size, above the largest the largest).
     */
    public ArenaSize preferredSize(int players) {
        ArenaSize best = null;
        int bestGap = Integer.MAX_VALUE;
        for (ArenaSize size : new ArenaSize[] {ArenaSize.SMALL, ArenaSize.MEDIUM, ArenaSize.LARGE}) {
            Range range = ranges.get(size);
            if (range.contains(players)) {
                return size;
            }
            int gap = players < range.min() ? range.min() - players : players - range.max();
            if (gap < bestGap) {
                best = size;
                bestGap = gap;
            }
        }
        return best;
    }

    public SelectionRules withOverride(SelectionOverride override) {
        if (override == null) {
            return this;
        }
        Map<ArenaSize, Range> merged = new EnumMap<>(ArenaSize.class);
        merged.putAll(ranges);
        merged.putAll(override.ranges());
        return new SelectionRules(enabled, override.missingSizePolicy() == null ? missingSizePolicy : override.missingSizePolicy(),
                override.strategy() == null ? strategy : override.strategy(), avoidRepeat, allowManualOverride, historySize,
                repeatPenalty, announce, merged);
    }

    /** One game's differences from the global rules; null fields and missing sizes inherit. */
    public record SelectionOverride(Map<ArenaSize, Range> ranges, MissingSizePolicy missingSizePolicy, Strategy strategy) {
        public SelectionOverride {
            ranges = Map.copyOf(ranges);
        }
    }
}
