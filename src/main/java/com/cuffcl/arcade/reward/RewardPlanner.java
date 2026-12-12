package com.cuffcl.arcade.reward;

import com.cuffcl.arcade.config.RewardSettings;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Pure reward calculation. Produces the complete list of reward slots for a finished match; the
 * result is deterministic for a given random seed, so retries never re-roll chances.
 */
public final class RewardPlanner {

    public static final String SLOT_PARTICIPATION = "participation";
    public static final String SLOT_PLACEMENT = "placement:";
    public static final String SLOT_WINNER = "winner_bonus";
    public static final String SLOT_STREAK = "streak_mystery";

    /**
     * Inputs for planning.
     *
     * @param ranking         finishing players best first (leavers excluded)
     * @param names           player names by id
     * @param startingPlayers players that started the match
     * @param streakBonus     battle pass XP bonus percent per player
     * @param mystery         players that earned the streak mystery reward this match
     */
    public record Input(String sessionId, String gameId, List<UUID> ranking, Map<UUID, String> names,
                        int startingPlayers, Map<UUID, Integer> streakBonus, List<UUID> mystery) { }

    private RewardPlanner() {
    }

    public static List<PlannedReward> plan(Input in, RewardSettings settings, Random random) {
        List<PlannedReward> out = new ArrayList<>();
        if (in.startingPlayers() < settings.minParticipants()) {
            return out;
        }
        double multiplier = in.startingPlayers() < settings.smallLobbyThreshold() ? settings.smallLobbyMultiplier() : 1.0;
        for (int i = 0; i < in.ranking().size(); i++) {
            UUID id = in.ranking().get(i);
            int place = i + 1;
            String name = in.names().getOrDefault(id, "");
            int bonus = in.streakBonus().getOrDefault(id, 0);
            add(out, in, id, name, SLOT_PARTICIPATION, settings.participation(), multiplier, bonus, random, List.of());
            RewardSettings.Bundle placement = settings.placement(place);
            if (!placement.isEmpty()) {
                add(out, in, id, name, SLOT_PLACEMENT + place, placement, multiplier, bonus, random, List.of());
            }
            if (place == 1 && !settings.winnerBonus().isEmpty()) {
                add(out, in, id, name, SLOT_WINNER, settings.winnerBonus(), multiplier, bonus, random, List.of());
            }
            if (in.mystery().contains(id)) {
                add(out, in, id, name, SLOT_STREAK, settings.streak().mysteryReward(), 1.0, 0, random,
                        settings.streak().mysteryCommands());
            }
        }
        return out;
    }

    private static void add(List<PlannedReward> out, Input in, UUID id, String name, String slot,
                            RewardSettings.Bundle bundle, double multiplier, int bonusPercent, Random random,
                            List<String> commands) {
        long currency = Math.round(bundle.currency() * multiplier);
        long xp = Math.round(bundle.battlePassXp() * multiplier * (1 + bonusPercent / 100.0));
        long tokens = bundle.tokens();
        if (bundle.tokenChance() > 0 && random.nextDouble() < bundle.tokenChance()) {
            tokens++;
        }
        boolean cosmetic = bundle.cosmeticChance() > 0 && random.nextDouble() < bundle.cosmeticChance();
        PlannedReward reward = new PlannedReward(in.sessionId(), id, name, in.gameId(), slot, currency, xp, tokens,
                cosmetic, commands);
        if (!reward.isEmpty()) {
            out.add(reward);
        }
    }

    /** Sums every slot of one player for the results screen. */
    public static PlannedReward totalFor(List<PlannedReward> plan, UUID playerId) {
        long c = 0;
        long x = 0;
        long t = 0;
        boolean k = false;
        String name = "";
        String game = "";
        String session = "";
        List<String> studio = new ArrayList<>();
        for (PlannedReward r : plan) {
            if (r.playerId().equals(playerId)) {
                studio.addAll(r.studio());
                c += r.currency();
                x += r.battlePassXp();
                t += r.tokens();
                k |= r.cosmetic();
                name = r.playerName();
                game = r.gameId();
                session = r.sessionId();
            }
        }
        return new PlannedReward(session, playerId, name, game, "total", c, x, t, k, List.of(), 0, "", studio);
    }
}
