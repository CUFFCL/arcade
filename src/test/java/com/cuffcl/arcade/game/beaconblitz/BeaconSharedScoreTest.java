package com.cuffcl.arcade.game.beaconblitz;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.game.games.beaconblitz.BeaconRules;
import com.cuffcl.arcade.game.games.beaconblitz.BeaconTuning;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Shared capture scoring: one point per second in total, split between everyone in the zone. */
class BeaconSharedScoreTest {

    private final BeaconTuning tuning = BeaconTuning.defaults();

    private static List<UUID> players(int n) {
        List<UUID> list = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            list.add(UUID.randomUUID());
        }
        return list;
    }

    private static void ticks(BeaconRules rules, List<UUID> inside, int n) {
        for (int i = 0; i < n; i++) {
            rules.awardTick(inside);
        }
    }

    @Test
    void defaultsShareTheBeacon() {
        assertTrue(tuning.contestedScores(), "shared scoring is the default");
    }

    @Test
    void ratesForOneTwoAndFourPlayers() {
        for (int n : new int[] {1, 2, 3, 4, 7, 12, 16}) {
            BeaconRules rules = new BeaconRules(tuning);
            List<UUID> inside = players(n);
            ticks(rules, inside, 20 * 10);
            for (UUID id : inside) {
                assertEquals(10.0 / n, rules.score(id), 1.0E-12, n + " players for 10 seconds");
            }
            assertEquals(1.0 / n, rules.ratePerPlayer(n), 1.0E-12);
        }
    }

    @Test
    void noPrecisionLostOverALongMatch() {
        BeaconRules rules = new BeaconRules(tuning);
        List<UUID> inside = players(3);
        // 3 players sharing for 5 minutes, tick by tick: exactly 100 points each
        ticks(rules, inside, 20 * 300);
        for (UUID id : inside) {
            assertEquals(100L * BeaconRules.UNITS_PER_POINT, rules.scoreUnits(id));
        }
    }

    @Test
    void enteringAndLeavingChangeTheSplitOnTheNextTick() {
        BeaconRules rules = new BeaconRules(tuning);
        List<UUID> p = players(3);
        ticks(rules, List.of(p.get(0)), 20);                       // alone: 1.0
        ticks(rules, List.of(p.get(0), p.get(1)), 20);             // 0.5 each
        ticks(rules, List.of(p.get(0), p.get(1), p.get(2)), 20);   // simultaneous entry of a third: 1/3 each
        ticks(rules, List.of(p.get(1), p.get(2)), 20);             // first one leaves: 0.5 each
        assertEquals(1.0 + 0.5 + 1.0 / 3, rules.score(p.get(0)), 1.0E-9);
        assertEquals(0.5 + 1.0 / 3 + 0.5, rules.score(p.get(1)), 1.0E-9);
        assertEquals(1.0 / 3 + 0.5, rules.score(p.get(2)), 1.0E-9);
    }

    @Test
    void disconnectedAndEliminatedPlayersStopSharingAtOnce() {
        BeaconRules rules = new BeaconRules(tuning);
        List<UUID> p = players(4);
        ticks(rules, p, 20);
        // the game only passes alive, online players: a leaver simply drops out of the list
        List<UUID> remaining = p.subList(0, 3);
        ticks(rules, remaining, 20);
        assertEquals(0.25, rules.score(p.get(3)), 1.0E-9, "kept what they earned, earns nothing after leaving");
        assertEquals(0.25 + 1.0 / 3, rules.score(p.get(0)), 1.0E-9);
    }

    @Test
    void duplicateEntriesNeverDoubleAShare() {
        BeaconRules rules = new BeaconRules(tuning);
        List<UUID> p = players(2);
        rules.awardSecond(List.of(p.get(0), p.get(0), p.get(1)));
        assertEquals(0.5, rules.score(p.get(0)), 1.0E-12);
        assertEquals(0.5, rules.score(p.get(1)), 1.0E-12);
    }

    @Test
    void equalSharingIsAnExactTieAndNotAWin() {
        BeaconRules rules = new BeaconRules(tuning);
        List<UUID> p = players(2);
        ticks(rules, p, 20 * 40);
        assertEquals(rules.scoreUnits(p.get(0)), rules.scoreUnits(p.get(1)));
        assertNull(rules.leaderAtLeast(20));
        ticks(rules, List.of(p.get(1)), 1);
        assertEquals(p.get(1), rules.leaderAtLeast(20), "one tick alone breaks the tie");
        assertEquals(p.get(1), rules.ranking(p).get(0));
    }

    @Test
    void scoreboardFormatIsReadable() {
        assertEquals("12", BeaconRules.format(12.0));
        assertEquals("12.5", BeaconRules.format(12.5));
        assertEquals("0.3", BeaconRules.format(1.0 / 3));
        assertEquals("19.9", BeaconRules.format(19.999), "never rounds up to a target not yet reached");
    }

    @Test
    void disabledSharingPaysNobodyOnAContestedBeacon() {
        BeaconTuning off = new BeaconTuning(3.5, 3, 10, 20, 60, 20, 0.25, 30, false, 5, 0.5, 10);
        BeaconRules rules = new BeaconRules(off);
        List<UUID> p = players(2);
        ticks(rules, p, 40);
        assertEquals(0, rules.score(p.get(0)), 1.0E-12);
        assertEquals(0, rules.ratePerPlayer(2), 1.0E-12);
    }
}
