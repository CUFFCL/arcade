package com.cuffcl.arcade.reward.studio;

import com.cuffcl.arcade.reward.PlannedReward;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Pure planning of Reward Studio rewards for a finished match: one ledger slot per player per
 * earned reward, with every chance rolled now, so a retry later delivers exactly the same thing.
 */
public final class StudioPlanner {

    public static final String SLOT_PREFIX = "studio:";

    /**
     * @param ranking         finishers, best first (players who left are not in it)
     * @param startingPlayers players who started the match
     * @param minPlayers      matches that started with fewer pay nothing (the same anti-farming rule as the base rewards)
     * @param winsAfter       per player: wins of this game after this match (-1 or absent when unknown)
     * @param totalWinsAfter  per player: wins of all games after this match (for the defaults' milestones)
     */
    public record Input(String sessionId, String gameId, String arenaId, List<UUID> ranking, Map<UUID, String> names,
                        int startingPlayers, int minPlayers, Map<UUID, Integer> winsAfter, Map<UUID, Integer> totalWinsAfter) { }

    private StudioPlanner() {
    }

    public static List<PlannedReward> plan(Input in, StudioConfig config, Random random) {
        List<PlannedReward> out = new ArrayList<>();
        if (in.startingPlayers() < in.minPlayers()) {
            return out;
        }
        for (int i = 0; i < in.ranking().size(); i++) {
            UUID id = in.ranking().get(i);
            int place = i + 1;
            plan(out, in, id, place, in.gameId(), "g", config, random, in.winsAfter().getOrDefault(id, -1));
            if (config.scope(in.gameId()).useDefaults()) {
                plan(out, in, id, place, StudioConfig.DEFAULTS, "d", config, random, in.totalWinsAfter().getOrDefault(id, -1));
            }
        }
        return out;
    }

    private static void plan(List<PlannedReward> out, Input in, UUID id, int place, String scopeId, String tag,
                             StudioConfig config, Random random, int wins) {
        StudioConfig.Scope scope = config.scope(scopeId);
        for (var entry : scope.rewards().entrySet()) {
            RewardCondition condition = RewardCondition.parse(entry.getKey());
            if (condition == null || !condition.matches(place, wins)) {
                continue;
            }
            for (StudioReward reward : entry.getValue()) {
                if (!reward.enabled() || !reward.valid()) {
                    continue;
                }
                // rolled for every candidate in a fixed order, so one result never shifts another's roll
                double roll = random.nextDouble();
                if (reward.chance() < 1.0 && roll >= reward.chance()) {
                    continue;
                }
                String slot = SLOT_PREFIX + tag + ":" + condition.key() + ":" + reward.id();
                out.add(PlannedReward.studio(in.sessionId(), id, in.names().getOrDefault(id, ""), in.gameId(), slot, place,
                        in.arenaId(), reward.encode()));
            }
        }
    }
}
