package com.cuffcl.arcade.cinematic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SkipVoteTrackerTest {

    private static List<UUID> players(SkipVoteTracker tracker, int count) {
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            UUID id = UUID.randomUUID();
            tracker.addEligible(id);
            ids.add(id);
        }
        return ids;
    }

    @Test
    void seventyPercentOfTenNeedsSevenVotes() {
        SkipVoteTracker tracker = new SkipVoteTracker(0.7);
        List<UUID> ids = players(tracker, 10);
        assertEquals(7, tracker.required());
        for (int i = 0; i < 6; i++) {
            tracker.vote(ids.get(i));
        }
        assertFalse(tracker.shouldSkip());
        tracker.vote(ids.get(6));
        assertTrue(tracker.shouldSkip());
    }

    @Test
    void duplicateAndIneligibleVotesAreIgnored() {
        SkipVoteTracker tracker = new SkipVoteTracker(0.7);
        List<UUID> ids = players(tracker, 3);
        assertTrue(tracker.vote(ids.get(0)));
        assertFalse(tracker.vote(ids.get(0)));
        assertFalse(tracker.vote(UUID.randomUUID()));
        assertEquals(1, tracker.votes());
    }

    @Test
    void leaverStopsCountingTowardsTheThreshold() {
        SkipVoteTracker tracker = new SkipVoteTracker(0.7);
        List<UUID> ids = players(tracker, 4);
        tracker.vote(ids.get(0));
        tracker.vote(ids.get(1));
        assertEquals(3, tracker.required());
        assertFalse(tracker.shouldSkip());
        tracker.removeEligible(ids.get(3));
        assertEquals(3, tracker.eligibleCount());
        assertEquals(3, tracker.required());
        tracker.removeEligible(ids.get(2));
        assertEquals(2, tracker.required());
        assertTrue(tracker.shouldSkip());
    }

    @Test
    void leaverVoteIsWithdrawn() {
        SkipVoteTracker tracker = new SkipVoteTracker(0.5);
        List<UUID> ids = players(tracker, 2);
        tracker.vote(ids.get(0));
        assertTrue(tracker.shouldSkip());
        tracker.removeEligible(ids.get(0));
        assertEquals(0, tracker.votes());
        assertFalse(tracker.shouldSkip());
    }

    @Test
    void emptyAudienceNeverSkipsAndThresholdIsValidated() {
        assertFalse(new SkipVoteTracker(0.7).shouldSkip());
        assertThrows(IllegalArgumentException.class, () -> new SkipVoteTracker(0));
        assertThrows(IllegalArgumentException.class, () -> new SkipVoteTracker(1.5));
    }
}
