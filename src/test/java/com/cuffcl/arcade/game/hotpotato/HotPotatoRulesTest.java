package com.cuffcl.arcade.game.hotpotato;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.game.games.hotpotato.HotPotatoTuning;
import com.cuffcl.arcade.game.games.hotpotato.LaunchPlanner;
import com.cuffcl.arcade.game.games.hotpotato.PotatoRules;
import com.cuffcl.arcade.util.MathUtil;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class HotPotatoRulesTest {

    private final HotPotatoTuning t = HotPotatoTuning.defaults();

    private static List<UUID> players(int n) {
        List<UUID> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            out.add(UUID.randomUUID());
        }
        return out;
    }

    @Test
    void potatoCountIsSaneForEveryLobbySize() {
        for (int alive = 2; alive <= 100; alive++) {
            for (int round = 1; round <= 30; round++) {
                for (boolean overtime : new boolean[] {false, true}) {
                    int n = PotatoRules.potatoCount(alive, round, overtime, t);
                    assertTrue(n >= 1, "at least one potato");
                    assertTrue(n < alive, "someone must be safe");
                    assertTrue(n <= Math.max(1, Math.floor(alive * t.maxHolderFraction())),
                            "never an unreasonable share: " + n + " of " + alive);
                }
            }
        }
        assertEquals(1, PotatoRules.potatoCount(2, 10, true, t), "final two always get exactly one potato");
    }

    @Test
    void potatoesRampUpGradually() {
        assertEquals(1, PotatoRules.potatoCount(24, 1, false, t));
        assertEquals(2, PotatoRules.potatoCount(24, 2, false, t));
        assertEquals(3, PotatoRules.potatoCount(24, 3, false, t));
        assertEquals(1, PotatoRules.potatoCount(5, 3, false, t), "small lobbies keep one potato");
    }

    @Test
    void roundLengthScalesAndClamps() {
        assertTrue(PotatoRules.roundTicks(2, false, false, t) >= t.roundSecondsMin() * 20);
        assertTrue(PotatoRules.roundTicks(100, false, false, t) <= t.roundSecondsMax() * 20);
        assertTrue(PotatoRules.roundTicks(30, false, false, t) > PotatoRules.roundTicks(5, false, false, t));
        assertEquals(t.suddenDeathRoundSeconds() * 20, PotatoRules.roundTicks(2, true, true, t));
        assertEquals(t.overtimeRoundSeconds() * 20, PotatoRules.roundTicks(20, false, true, t));
    }

    @Test
    void passingTransfersAndAntiReturnBlocksImmediateReturn() {
        PotatoRules rules = new PotatoRules(t);
        List<UUID> ids = players(6);
        UUID holder = rules.startRound(ids, 1, new Random(1)).get(0);
        UUID other = ids.stream().filter(id -> !id.equals(holder)).findFirst().orElseThrow();
        assertEquals(PotatoRules.PassResult.PASSED, rules.pass(holder, other, true, 100, t.antiReturnTicks()));
        assertTrue(rules.holds(other));
        assertFalse(rules.holds(holder));
        assertEquals(PotatoRules.PassResult.ANTI_RETURN, rules.pass(other, holder, true, 110, t.antiReturnTicks()));
        assertEquals(PotatoRules.PassResult.PASSED, rules.pass(other, holder, true, 100 + t.antiReturnTicks(), t.antiReturnTicks()));
    }

    @Test
    void antiReturnOnlyBlocksThePreviousHolder() {
        PotatoRules rules = new PotatoRules(t);
        List<UUID> ids = players(6);
        UUID a = rules.startRound(ids, 1, new Random(2)).get(0);
        List<UUID> others = ids.stream().filter(id -> !id.equals(a)).toList();
        rules.pass(a, others.get(0), true, 0, t.antiReturnTicks());
        assertEquals(PotatoRules.PassResult.PASSED, rules.pass(others.get(0), others.get(1), true, 1, t.antiReturnTicks()));
    }

    @Test
    void invalidPassesAreRefused() {
        PotatoRules rules = new PotatoRules(t);
        List<UUID> ids = players(6);
        List<UUID> holders = rules.startRound(ids, 2, new Random(3));
        UUID nonHolder = ids.stream().filter(id -> !holders.contains(id)).findFirst().orElseThrow();
        assertEquals(PotatoRules.PassResult.NOT_HOLDER, rules.pass(nonHolder, holders.get(0), true, 0, 0));
        assertEquals(PotatoRules.PassResult.TARGET_HOLDS, rules.pass(holders.get(0), holders.get(1), true, 0, 0));
        assertEquals(PotatoRules.PassResult.TARGET_NOT_ALIVE, rules.pass(holders.get(0), nonHolder, false, 0, 0));
    }

    @Test
    void explosionEliminatesEveryHolderAndClears() {
        PotatoRules rules = new PotatoRules(t);
        List<UUID> ids = players(12);
        List<UUID> holders = rules.startRound(ids, 3, new Random(4));
        assertEquals(holders.size(), rules.explode().size());
        assertTrue(rules.holders().isEmpty());
    }

    @Test
    void newRoundPrefersPlayersWhoDidNotJustHoldIt() {
        PotatoRules rules = new PotatoRules(t);
        List<UUID> ids = players(10);
        List<UUID> first = rules.startRound(ids, 2, new Random(5));
        rules.explode();
        List<UUID> remaining = ids.stream().filter(id -> !first.contains(id)).toList();
        List<UUID> second = rules.startRound(new ArrayList<>(ids), 2, new Random(6));
        for (UUID id : second) {
            assertTrue(remaining.contains(id));
        }
    }

    @Test
    void leavingHolderPassesThePotatoOn() {
        PotatoRules rules = new PotatoRules(t);
        List<UUID> ids = players(5);
        UUID holder = rules.startRound(ids, 1, new Random(7)).get(0);
        UUID next = rules.reassign(holder, ids, new Random(8));
        assertNotNull(next);
        assertTrue(rules.holds(next));
        assertFalse(rules.holds(holder));
    }

    @Test
    void launchNeverExceedsTheSafeFloor() {
        double[] safe = new double[32];
        for (int i = 0; i < safe.length; i++) {
            safe[i] = i % 4 == 0 ? 2.0 : 12.0;
        }
        List<LaunchPlanner.Launch> plan = LaunchPlanner.plan(24, 7.0, safe, new Random(9));
        assertEquals(24, plan.size());
        for (LaunchPlanner.Launch l : plan) {
            int index = Math.floorMod((int) Math.round(MathUtil.wrapRadians(l.angle()) / MathUtil.TAU * 32), 32);
            assertTrue(l.radius() <= safe[index] * 0.85 + 1.0E-9);
            assertTrue(l.speed() <= 1.0);
        }
        double gap = MathUtil.angleDistance(plan.get(0).angle(), plan.get(1).angle());
        assertEquals(MathUtil.TAU / 24, gap, 1.0E-9);
    }
}
