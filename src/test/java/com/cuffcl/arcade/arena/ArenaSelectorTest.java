package com.cuffcl.arcade.arena;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.arena.selection.ArenaSelector;
import com.cuffcl.arcade.arena.selection.ArenaSelector.Candidate;
import com.cuffcl.arcade.arena.selection.SelectionRules;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The choice itself: thresholds, boundaries, fallbacks, weights and history. */
class ArenaSelectorTest {

    private static final SelectionRules RULES = SelectionRules.defaults();
    private static final Candidate S = new Candidate("s", ArenaSize.SMALL, 2, 6, 0, 1);
    private static final Candidate M = new Candidate("m", ArenaSize.MEDIUM, 7, 14, 0, 1);
    private static final Candidate L = new Candidate("l", ArenaSize.LARGE, 15, 30, 0, 1);

    private static ArenaSelector.Result pick(List<Candidate> arenas, int players) {
        return ArenaSelector.select(arenas, players, RULES, List.of(), new Random(1));
    }

    private static SelectionRules strict() {
        return new SelectionRules(true, SelectionRules.MissingSizePolicy.STRICT, RULES.strategy(), true, true, 3, 0.25, true, RULES.ranges());
    }

    @ParameterizedTest(name = "{0} players take {1}")
    @CsvSource({"2, s", "4, s", "6, s", "7, m", "10, m", "14, m", "15, l", "20, l", "30, l"})
    void everyThresholdAndBoundaryOfTheThreeSizes(int players, String expected) {
        ArenaSelector.Result r = pick(List.of(S, M, L), players);
        assertEquals(expected, r.arenaId().orElseThrow());
        assertEquals(ArenaSelector.Fit.EXACT, r.fit());
    }

    @ParameterizedTest(name = "{0} players want {1}")
    @CsvSource({"1, SMALL", "2, SMALL", "6, SMALL", "7, MEDIUM", "14, MEDIUM", "15, LARGE", "30, LARGE", "31, LARGE", "500, LARGE"})
    void thePreferredSizeOfAnyPlayerCount(int players, ArenaSize expected) {
        assertEquals(expected, RULES.preferredSize(players));
    }

    @Test
    void anArenaIsNeverGivenMorePlayersThanItsMaximumUnderAnySettings() {
        for (SelectionRules rules : List.of(RULES, strict())) {
            ArenaSelector.Result r = ArenaSelector.select(List.of(S, M), 15, rules, List.of(), new Random(1));
            assertFalse(r.found(), "no arena holds 15");
            assertTrue(r.rejected().get("m").contains("14"), "and it says why: " + r.rejected());
        }
    }

    @Test
    void withNoSmallArenaFourPlayersUseTheMediumOneWhenThePolicyAllowsIt() {
        ArenaSelector.Result r = pick(List.of(M, L), 4);
        assertEquals("m", r.arenaId().orElseThrow(), "the closest to being full enough");
        assertEquals(ArenaSelector.Fit.UNDERFILLED, r.fit());
        assertEquals(ArenaSize.SMALL, r.preferredSize());
    }

    @Test
    void underStrictAnArenaBelowItsMinimumIsNotUsed() {
        ArenaSelector.Result r = ArenaSelector.select(List.of(M, L), 4, strict(), List.of(), new Random(1));
        assertFalse(r.found());
        assertTrue(r.rejected().get("m").contains("at least 7"));
    }

    @Test
    void onlyOneArenaIsUsedWheneverItCanHoldThePlayers() {
        assertEquals("m", pick(List.of(M), 2).arenaId().orElseThrow());
        assertEquals("m", pick(List.of(M), 14).arenaId().orElseThrow());
        assertFalse(pick(List.of(M), 15).found());
    }

    @Test
    void noArenasAtAllIsAnAnswerNotACrash() {
        ArenaSelector.Result r = pick(List.of(), 4);
        assertFalse(r.found());
        assertEquals(ArenaSize.SMALL, r.preferredSize());
    }

    @Test
    void anArenaFromBeforeSizesTakesEveryCountButASizedOneThatFitsComesFirst() {
        Candidate old = new Candidate("old", ArenaSize.ANY, 2, 40, 0, 1);
        assertEquals("old", pick(List.of(old), 2).arenaId().orElseThrow());
        assertEquals("old", pick(List.of(old), 40).arenaId().orElseThrow());
        assertEquals("s", pick(List.of(old, S), 4).arenaId().orElseThrow());
        assertEquals("old", pick(List.of(old, S), 20).arenaId().orElseThrow(), "the small one cannot hold 20");
    }

    @Test
    void aCapacityOverrideBeatsTheSizeNameWhenItFits() {
        Candidate bigSmall = new Candidate("bs", ArenaSize.SMALL, 2, 20, 0, 1);
        ArenaSelector.Result r = pick(List.of(bigSmall), 18);
        assertEquals("bs", r.arenaId().orElseThrow());
        assertEquals(ArenaSelector.Fit.CAPACITY, r.fit());
    }

    @Test
    void theNearestSizeIsUsedWhenTheWantedOneIsMissing() {
        Candidate wideMedium = new Candidate("wm", ArenaSize.MEDIUM, 2, 30, 0, 1);
        Candidate wideLarge = new Candidate("wl", ArenaSize.LARGE, 2, 30, 0, 1);
        assertEquals("wm", pick(List.of(wideMedium, wideLarge), 4).arenaId().orElseThrow());
    }

    @Test
    void capacityOnlyTreatsEveryFittingArenaAlike() {
        SelectionRules rules = new SelectionRules(true, RULES.missingSizePolicy(), SelectionRules.Strategy.CAPACITY_ONLY, true, true,
                3, 0.25, true, RULES.ranges());
        Candidate wideMedium = new Candidate("wm", ArenaSize.MEDIUM, 2, 30, 0, 1);
        Candidate wideLarge = new Candidate("wl", ArenaSize.LARGE, 2, 30, 0, 1);
        Map<String, Integer> seen = new HashMap<>();
        Random random = new Random(3);
        for (int i = 0; i < 400; i++) {
            seen.merge(ArenaSelector.select(List.of(wideMedium, wideLarge), 4, rules, List.of(), random).arenaId().orElseThrow(), 1, Integer::sum);
        }
        assertTrue(seen.get("wm") > 120 && seen.get("wl") > 120, "both are used: " + seen);
    }

    @Test
    void weightsSetHowOftenEqualArenasAreChosen() {
        Candidate a = new Candidate("a", ArenaSize.SMALL, 2, 6, 0, 3);
        Candidate b = new Candidate("b", ArenaSize.SMALL, 2, 6, 0, 1);
        Map<String, Integer> seen = new HashMap<>();
        Random random = new Random(5);
        for (int i = 0; i < 4000; i++) {
            seen.merge(ArenaSelector.select(List.of(a, b), 4, RULES, List.of(), random).arenaId().orElseThrow(), 1, Integer::sum);
        }
        double ratio = seen.get("a") / (double) seen.get("b");
        assertTrue(ratio > 2.5 && ratio < 3.6, "about 3 to 1: " + seen);
    }

    @Test
    void theRecommendedCountMakesAnArenaMoreLikely() {
        Candidate near = new Candidate("near", ArenaSize.SMALL, 2, 6, 4, 1);
        Candidate far = new Candidate("far", ArenaSize.SMALL, 2, 6, 2, 1);
        Map<String, Integer> seen = new HashMap<>();
        Random random = new Random(7);
        for (int i = 0; i < 2000; i++) {
            seen.merge(ArenaSelector.select(List.of(near, far), 4, RULES, List.of(), random).arenaId().orElseThrow(), 1, Integer::sum);
        }
        assertTrue(seen.get("near") > seen.get("far"), "" + seen);
    }

    @Test
    void theLastArenaIsNotRepeatedWhileAnotherFits() {
        Candidate a = new Candidate("a", ArenaSize.SMALL, 2, 6, 0, 100);
        Candidate b = new Candidate("b", ArenaSize.SMALL, 2, 6, 0, 1);
        Random random = new Random(9);
        for (int i = 0; i < 200; i++) {
            assertEquals("b", ArenaSelector.select(List.of(a, b), 4, RULES, List.of("a"), random).arenaId().orElseThrow());
        }
    }

    @Test
    void aroundThreeArenasTheRotationVisitsAll() {
        List<Candidate> arenas = List.of(new Candidate("a", ArenaSize.SMALL, 2, 6, 0, 1), new Candidate("b", ArenaSize.SMALL, 2, 6, 0, 1),
                new Candidate("c", ArenaSize.SMALL, 2, 6, 0, 1));
        List<String> history = new ArrayList<>();
        Random random = new Random(11);
        Map<String, Integer> seen = new HashMap<>();
        String last = null;
        for (int i = 0; i < 300; i++) {
            String id = ArenaSelector.select(arenas, 4, RULES, List.copyOf(history), random).arenaId().orElseThrow();
            assertNotEquals(last, id, "never twice in a row");
            last = id;
            seen.merge(id, 1, Integer::sum);
            history.remove(id);
            history.add(0, id);
        }
        assertEquals(3, seen.size());
        assertTrue(seen.values().stream().allMatch(n -> n > 60), "fairly: " + seen);
    }

    @Test
    void repeatingTheOnlyArenaIsFine() {
        assertEquals("s", ArenaSelector.select(List.of(S), 4, RULES, List.of("s"), new Random(1)).arenaId().orElseThrow());
    }

    @Test
    void withRepeatAvoidanceOffHistoryDoesNotMatter() {
        SelectionRules rules = new SelectionRules(true, RULES.missingSizePolicy(), RULES.strategy(), false, true, 3, 0.25, true, RULES.ranges());
        Candidate a = new Candidate("a", ArenaSize.SMALL, 2, 6, 0, 1);
        Candidate b = new Candidate("b", ArenaSize.SMALL, 2, 6, 0, 1);
        Map<String, Integer> seen = new HashMap<>();
        Random random = new Random(13);
        for (int i = 0; i < 400; i++) {
            seen.merge(ArenaSelector.select(List.of(a, b), 4, rules, List.of("a"), random).arenaId().orElseThrow(), 1, Integer::sum);
        }
        assertTrue(seen.get("a") > 120, "" + seen);
    }

    @Test
    void perGameRangesMoveTheThresholds() {
        SelectionRules game = RULES.withOverride(new SelectionRules.SelectionOverride(
                Map.of(ArenaSize.SMALL, new SelectionRules.Range(2, 8), ArenaSize.MEDIUM, new SelectionRules.Range(9, 20)), null, null));
        assertEquals(ArenaSize.SMALL, game.preferredSize(8));
        assertEquals(ArenaSize.MEDIUM, game.preferredSize(9));
        assertEquals(ArenaSize.LARGE, game.preferredSize(21));
        assertEquals(ArenaSize.LARGE, RULES.withOverride(null).preferredSize(21));
        assertEquals(ArenaSize.MEDIUM, RULES.preferredSize(8), "the global rules are untouched");
    }

    @Test
    void aPerGamePolicyReplacesTheGlobalOne() {
        SelectionRules game = RULES.withOverride(new SelectionRules.SelectionOverride(Map.of(), SelectionRules.MissingSizePolicy.STRICT, null));
        assertEquals(SelectionRules.MissingSizePolicy.STRICT, game.missingSizePolicy());
        assertEquals(RULES.strategy(), game.strategy());
    }
}
