package com.cuffcl.arcade.scheduler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import org.junit.jupiter.api.Test;

class GameSelectorTest {

    private static Map<String, Double> weights() {
        Map<String, Double> w = new LinkedHashMap<>();
        w.put("hot_potato", 20.0);
        w.put("balley", 20.0);
        w.put("core_collapse", 15.0);
        w.put("meteor_panic", 15.0);
        w.put("rift_run", 10.0);
        w.put("pulse_tiles", 10.0);
        w.put("hexfall", 5.0);
        w.put("time_bomb", 5.0);
        return w;
    }

    @Test
    void neverRepeatsTheLastGameWhenAlternativesExist() {
        Random r = new Random(1);
        for (int i = 0; i < 2000; i++) {
            Optional<String> pick = GameSelector.select(weights(), List.of("hot_potato"), 0.15, r);
            assertNotEquals("hot_potato", pick.orElseThrow());
        }
    }

    @Test
    void singleCandidateMayRepeat() {
        Map<String, Double> w = Map.of("hexfall", 5.0);
        assertEquals("hexfall", GameSelector.select(w, List.of("hexfall"), 0.15, new Random(2)).orElseThrow());
    }

    @Test
    void disabledGamesAreNeverPicked() {
        Map<String, Double> w = new HashMap<>(weights());
        w.put("time_bomb", 0.0);
        Random r = new Random(3);
        for (int i = 0; i < 2000; i++) {
            assertNotEquals("time_bomb", GameSelector.select(w, List.of(), 0.15, r).orElseThrow());
        }
    }

    @Test
    void nothingToPickReturnsEmpty() {
        assertTrue(GameSelector.select(Map.of("a", 0.0), List.of(), 0.15, new Random(4)).isEmpty());
    }

    @Test
    void distributionFollowsWeights() {
        Random r = new Random(5);
        Map<String, Integer> counts = new HashMap<>();
        int n = 40_000;
        for (int i = 0; i < n; i++) {
            counts.merge(GameSelector.select(weights(), List.of(), 0.15, r).orElseThrow(), 1, Integer::sum);
        }
        assertEquals(0.2, counts.get("hot_potato") / (double) n, 0.015);
        assertEquals(0.05, counts.get("hexfall") / (double) n, 0.01);
    }

    @Test
    void recentGamesArePenalised() {
        int n = 20_000;
        double penalised = share(List.of("time_bomb", "balley"), "balley", n, 6);
        double unpenalised = share(List.of("time_bomb"), "balley", n, 7);
        assertTrue(penalised < unpenalised - 0.03, "recent game " + penalised + " vs " + unpenalised);
        double strongly = share(List.of("time_bomb", "balley"), "balley", n, 8);
        assertTrue(strongly > 0.05, "older history entries recover gradually");
    }

    private static double share(List<String> history, String game, int n, long seed) {
        Random r = new Random(seed);
        int hits = 0;
        for (int i = 0; i < n; i++) {
            if (GameSelector.select(weights(), history, 0.15, r).orElseThrow().equals(game)) {
                hits++;
            }
        }
        return hits / (double) n;
    }
}
