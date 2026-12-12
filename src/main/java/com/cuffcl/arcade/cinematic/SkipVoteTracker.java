package com.cuffcl.arcade.cinematic;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Counts skip votes and decides when a cinematic should end early for everyone. */
public final class SkipVoteTracker {

    private final double threshold;
    private final Set<UUID> eligible = new HashSet<>();
    private final Set<UUID> votes = new HashSet<>();

    public SkipVoteTracker(double threshold) {
        if (threshold <= 0 || threshold > 1) {
            throw new IllegalArgumentException("threshold must be in (0, 1]");
        }
        this.threshold = threshold;
    }

    public void addEligible(UUID id) {
        eligible.add(id);
    }

    public void removeEligible(UUID id) {
        eligible.remove(id);
        votes.remove(id);
    }

    /** Registers a vote; returns true if this was a new vote. */
    public boolean vote(UUID id) {
        return eligible.contains(id) && votes.add(id);
    }

    public boolean hasVoted(UUID id) {
        return votes.contains(id);
    }

    public int votes() {
        return votes.size();
    }

    public int eligibleCount() {
        return eligible.size();
    }

    /** Votes needed to skip: {@code ceil(eligible * threshold)}, at least one. */
    public int required() {
        return Math.max(1, (int) Math.ceil(threshold * eligible.size() - 1.0E-9));
    }

    public boolean shouldSkip() {
        return !eligible.isEmpty() && votes.size() >= required();
    }
}
