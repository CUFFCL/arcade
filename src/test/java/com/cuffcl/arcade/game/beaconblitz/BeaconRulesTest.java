package com.cuffcl.arcade.game.beaconblitz;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.game.games.beaconblitz.BeaconRules;
import com.cuffcl.arcade.game.games.beaconblitz.BeaconTuning;
import com.cuffcl.arcade.util.Vec3;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class BeaconRulesTest {

    private final BeaconTuning t = BeaconTuning.defaults();
    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();

    @Test
    void soloControlScoresContestScoresNothingWhenSharingIsOff() {
        BeaconTuning off = new BeaconTuning(3.5, 3, 10, 20, 60, 20, 0.25, 30, false, 5, 0.5, 10);
        BeaconRules rules = new BeaconRules(off);
        rules.awardSecond(List.of(a));
        rules.awardSecond(List.of(a));
        rules.awardSecond(List.of(a, b));
        rules.awardSecond(List.of());
        assertEquals(2, rules.score(a));
        assertEquals(0, rules.score(b));
        assertEquals(BeaconRules.Control.CONTESTED, BeaconRules.evaluate(List.of(a, b)).control());
    }

    @Test
    void sharedScoringSplitsTheBeaconsPointBetweenEveryoneInside() {
        BeaconTuning shared = new BeaconTuning(3.5, 3, 10, 20, 60, 20, 0.25, 30, true, 5, 0.5, 10);
        BeaconRules rules = new BeaconRules(shared);
        rules.awardSecond(List.of(a, b));
        assertEquals(0.5, rules.score(a), 1.0E-12);
        assertEquals(0.5, rules.score(b), 1.0E-12);
    }

    @Test
    void reachingTheTargetTogetherIsNotAWinUntilSomeoneLeads() {
        BeaconTuning shared = new BeaconTuning(3.5, 3, 10, 20, 60, 20, 0.25, 30, true, 5, 0.5, 10);
        BeaconRules rules = new BeaconRules(shared);
        for (int i = 0; i < 6; i++) {
            rules.awardSecond(List.of(a, b));
        }
        assertEquals(3.0, rules.score(a), 1.0E-12);
        assertEquals(null, rules.leaderAtLeast(3), "both at the target: no arbitrary winner");
        rules.awardSecond(List.of(b));
        assertEquals(b, rules.leaderAtLeast(3));
        assertEquals(null, rules.leaderAtLeast(5), "leader below the target");
    }

    @Test
    void captureRadiusUsesSquaredDistance() {
        Vec3 beacon = new Vec3(0, 64, 0);
        assertTrue(BeaconRules.inside(new Vec3(3, 64, 0), beacon, 3.5, 3));
        assertTrue(!BeaconRules.inside(new Vec3(3, 64, 3), beacon, 3.5, 3));
        assertTrue(!BeaconRules.inside(new Vec3(0, 70, 0), beacon, 3.5, 3));
    }

    @Test
    void targetScoreScalesWithPlayersWithinBounds() {
        assertEquals(20, BeaconRules.targetScore(1, t));
        assertEquals(25, BeaconRules.targetScore(20, t));
        assertEquals(30, BeaconRules.targetScore(200, t));
    }

    @Test
    void relocationNeverPicksTheSamePoint() {
        Random r = new Random(1);
        for (int i = 0; i < 1000; i++) {
            int current = i % 5;
            assertNotEquals(current, BeaconRules.nextIndex(current, 5, r));
        }
        assertEquals(0, BeaconRules.nextIndex(0, 1, r));
    }

    @Test
    void goldenBeaconNeedsContinuousUncontestedControl() {
        BeaconRules rules = new BeaconRules(t);
        int required = 100;
        for (int i = 0; i < 60; i++) {
            assertNull(rules.tickOvertime(List.of(a), required));
        }
        assertNull(rules.tickOvertime(List.of(a, b), required), "contest resets the capture");
        assertEquals(0, rules.captureTicks());
        UUID winner = null;
        for (int i = 0; i < required && winner == null; i++) {
            winner = rules.tickOvertime(List.of(b), required);
        }
        assertEquals(b, winner);
    }

    @Test
    void leavingAlsoResetsCapture() {
        BeaconRules rules = new BeaconRules(t);
        for (int i = 0; i < 50; i++) {
            rules.tickOvertime(List.of(a), 100);
        }
        rules.tickOvertime(List.of(), 100);
        assertEquals(0, rules.captureTicks());
    }
}
