package com.cuffcl.arcade.reward;

import com.cuffcl.arcade.config.ConfigIssues;
import com.cuffcl.arcade.config.ConfigReader;
import com.cuffcl.arcade.config.RewardSettings;
import com.cuffcl.arcade.support.TestResources;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RewardPlannerTest {

    static RewardSettings settings() throws Exception {
        YamlConfiguration yaml = TestResources.bundled("rewards.yml");
        return RewardSettings.load(new ConfigReader(yaml, "rewards.yml", new ConfigIssues()));
    }

    private static List<UUID> players(int n) {
        List<UUID> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            out.add(UUID.randomUUID());
        }
        return out;
    }

    private static RewardPlanner.Input input(List<UUID> ranking, int starting, Map<UUID, Integer> bonus, List<UUID> mystery) {
        Map<UUID, String> names = new HashMap<>();
        for (UUID id : ranking) {
            names.put(id, "p" + names.size());
        }
        return new RewardPlanner.Input("session-1", "hot_potato", ranking, names, starting, bonus, mystery);
    }

    @Test
    void participationAndPlacements() throws Exception {
        List<UUID> ranking = players(8);
        List<PlannedReward> plan = RewardPlanner.plan(input(ranking, 8, Map.of(), List.of()), settings(), new Random(1));
        Set<String> slots = new HashSet<>();
        for (PlannedReward r : plan) {
            assertTrue(slots.add(r.playerId() + "|" + r.slot()), "slots are unique per player");
        }
        PlannedReward first = RewardPlanner.totalFor(plan, ranking.get(0));
        PlannedReward second = RewardPlanner.totalFor(plan, ranking.get(1));
        PlannedReward third = RewardPlanner.totalFor(plan, ranking.get(2));
        PlannedReward last = RewardPlanner.totalFor(plan, ranking.get(7));
        assertEquals(1600, first.currency());
        assertEquals(175, first.battlePassXp());
        assertTrue(first.tokens() >= 1);
        assertEquals(1000, second.currency());
        assertEquals(600, third.currency());
        assertEquals(100, last.currency());
        assertEquals(25, last.battlePassXp());
    }

    @Test
    void tooFewPlayersPayNothing() throws Exception {
        List<UUID> ranking = players(2);
        assertTrue(RewardPlanner.plan(input(ranking, 2, Map.of(), List.of()), settings(), new Random(2)).isEmpty());
    }

    @Test
    void smallLobbiesPayLess() throws Exception {
        List<UUID> ranking = players(4);
        PlannedReward first = RewardPlanner.totalFor(
                RewardPlanner.plan(input(ranking, 4, Map.of(), List.of()), settings(), new Random(3)), ranking.get(0));
        assertEquals(800, first.currency());
    }

    @Test
    void streakBonusAppliesToBattlePassXpOnly() throws Exception {
        List<UUID> ranking = players(10);
        UUID last = ranking.get(9);
        PlannedReward withBonus = RewardPlanner.totalFor(RewardPlanner.plan(
                input(ranking, 10, Map.of(last, 10), List.of()), settings(), new Random(4)), last);
        assertEquals(100, withBonus.currency());
        assertEquals(28, withBonus.battlePassXp());
    }

    @Test
    void mysteryRewardIsItsOwnSlot() throws Exception {
        List<UUID> ranking = players(6);
        UUID lucky = ranking.get(3);
        List<PlannedReward> plan = RewardPlanner.plan(input(ranking, 6, Map.of(), List.of(lucky)), settings(), new Random(5));
        assertTrue(plan.stream().anyMatch(r -> r.playerId().equals(lucky) && r.slot().equals(RewardPlanner.SLOT_STREAK)));
    }

    @Test
    void chancesAreDeterministicForASeed() throws Exception {
        List<UUID> ranking = players(12);
        List<PlannedReward> a = RewardPlanner.plan(input(ranking, 12, Map.of(), List.of()), settings(), new Random(42));
        List<PlannedReward> b = RewardPlanner.plan(input(ranking, 12, Map.of(), List.of()), settings(), new Random(42));
        assertEquals(a, b);
    }

    @Test
    void payloadRoundTrip() {
        PlannedReward r = new PlannedReward("s", UUID.randomUUID(), "Steve", "hexfall", "placement:1", 1500, 150, 2, true,
                List.of("say hi; there", "give {player} diamond 1"));
        PlannedReward back = PlannedReward.decode(r.sessionId(), r.playerId(), r.slot(), r.encode());
        assertEquals(r, back);
    }
}
