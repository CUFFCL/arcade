package com.cuffcl.arcade.cinematic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;

/** The intro skip rule: {@code ceil(players * 0.5)} explicit votes, at least one. */
class SkipVoteMajorityTest {

    private static List<UUID> players(SkipVoteTracker tracker, int count) {
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            UUID id = UUID.randomUUID();
            tracker.addEligible(id);
            ids.add(id);
        }
        return ids;
    }

    @ParameterizedTest
    @CsvSource({"1,1", "2,1", "3,2", "4,2", "5,3", "6,3", "7,4", "9,5", "10,5", "11,6", "50,25"})
    void requiredVotesAreHalfRoundedUp(int players, int required) {
        SkipVoteTracker tracker = new SkipVoteTracker(0.5);
        List<UUID> ids = players(tracker, players);
        assertEquals(required, tracker.required());
        for (int i = 0; i < required - 1; i++) {
            tracker.vote(ids.get(i));
            assertFalse(tracker.shouldSkip(), "one vote short of the threshold");
        }
        tracker.vote(ids.get(required - 1));
        assertTrue(tracker.shouldSkip(), "exactly at the threshold");
    }

    @Test
    void aSinglePlayerCannotSkipForThreeOthers() {
        SkipVoteTracker tracker = new SkipVoteTracker(0.5);
        List<UUID> ids = players(tracker, 4);
        tracker.vote(ids.get(0));
        assertFalse(tracker.shouldSkip());
    }

    @Test
    void duplicateVotesCountOnce() {
        SkipVoteTracker tracker = new SkipVoteTracker(0.5);
        List<UUID> ids = players(tracker, 5);
        assertTrue(tracker.vote(ids.get(0)));
        assertFalse(tracker.vote(ids.get(0)));
        assertFalse(tracker.vote(ids.get(0)));
        assertEquals(1, tracker.votes());
        assertTrue(tracker.hasVoted(ids.get(0)));
    }

    @Test
    void disconnectedPlayersStopCountingImmediately() {
        SkipVoteTracker tracker = new SkipVoteTracker(0.5);
        List<UUID> ids = players(tracker, 5);
        tracker.vote(ids.get(0));
        tracker.vote(ids.get(1));
        assertEquals(3, tracker.required());
        // a voter leaves: their vote goes, and so does their place in the requirement
        tracker.removeEligible(ids.get(0));
        assertEquals(1, tracker.votes());
        assertEquals(2, tracker.required());
        assertFalse(tracker.shouldSkip());
        // a non-voter leaves: 1 of 3 needed 2, now 1 of 2 needs 1
        tracker.removeEligible(ids.get(4));
        assertEquals(2, tracker.eligibleCount() - 1);
        tracker.removeEligible(ids.get(3));
        assertTrue(tracker.shouldSkip());
    }

    @Test
    void outsidersAndLateSpectatorsCannotVote() {
        SkipVoteTracker tracker = new SkipVoteTracker(0.5);
        players(tracker, 3);
        assertFalse(tracker.vote(UUID.randomUUID()), "not a participant of this match");
        assertEquals(0, tracker.votes());
        assertEquals(2, tracker.required());
    }
}
