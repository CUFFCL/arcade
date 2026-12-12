package com.cuffcl.arcade.session;

import com.cuffcl.arcade.api.event.ArcadePlayerWinEvent;
import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.fx.SoundIds;
import com.cuffcl.arcade.reward.PlannedReward;
import com.cuffcl.arcade.reward.RewardPlanner;
import com.cuffcl.arcade.reward.studio.StudioPlanner;
import com.cuffcl.arcade.state.GameState;
import com.cuffcl.arcade.stats.StatsRecorder;
import com.cuffcl.arcade.stats.StreakPolicy;
import com.cuffcl.arcade.storage.ProfileData;
import com.cuffcl.arcade.ui.ResultsPresenter;
import com.cuffcl.arcade.util.Ticks;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * Victory presentation: a brief pause, VICTORY title, the winner's signature animation, results
 * and rewards. Players are released after a few seconds; nobody is held hostage on this screen.
 */
final class FinishPhase implements SessionPhase {

    private final GameSession s;
    private List<PlannedReward> plan = List.of();

    FinishPhase(GameSession session) {
        this.s = session;
    }

    @Override
    public void enter() {
        for (Player p : s.alivePlayers()) {
            s.core.snapshots().freeze(p);
        }
        UUID winnerId = s.finalRanking.isEmpty() ? null : s.finalRanking.get(0);
        Player winner = winnerId == null ? null : Bukkit.getPlayer(winnerId);
        String winnerName = winnerId == null ? "-" : nameOf(winnerId);
        Map<UUID, StreakPolicy.Result> streaks = applyStatsAndStreaks();
        plan = planRewards(streaks);
        if (winnerId != null && !s.options.testMode()) {
            s.fire(new ArcadePlayerWinEvent(s, winnerId, winnerName, s.participants.size()));
        }
        List<PlannedReward> studio = planStudio();
        if (!studio.isEmpty()) {
            List<PlannedReward> all = new ArrayList<>(plan);
            all.addAll(studio);
            plan = List.copyOf(all);
        }
        if (!plan.isEmpty()) {
            s.core.rewards().payout(plan).exceptionally(ex -> {
                s.core.logger().log(Level.SEVERE, "Reward payout failed for event " + s.shortId(), ex);
                return List.of();
            });
        }
        s.tasks.later(10, () -> {
            for (Player p : s.viewers()) {
                boolean won = p.getUniqueId().equals(winnerId);
                SessionHud.title(p, s.messages.get(won ? "victory.title-self" : "victory.title"),
                        s.messages.get("victory.subtitle", Messages.ph("winner", winnerName)), 5, 50, 15);
            }
            s.sounds.play(s.viewers(), SoundIds.VICTORY);
            if (winner != null && winner.isOnline()) {
                try {
                    s.game.victoryEffect(winner);
                } catch (RuntimeException ex) {
                    s.core.logger().log(Level.WARNING, "Victory effect failed in " + s.definition.id(), ex);
                }
            }
        });
        s.tasks.later(30, () -> s.sounds.play(s.viewers(), SoundIds.VICTORY_FANFARE));
        // QA previews show what a winner of a normal six-player match would receive; it is never paid
        List<PlannedReward> shown = s.options.qa() != null ? previewRewards() : plan;
        s.tasks.later(40, () -> ResultsPresenter.present(s, shown, streaks));
        s.core.logger().info("Event " + s.shortId() + " finished; winner " + winnerName + " after "
                + Ticks.formatDuration(s.gameTicks));
    }

    @Override
    public void tick() {
        long total = s.arcade.session().resultsSeconds() * (long) Ticks.PER_SECOND;
        if (s.stateTicks >= total) {
            s.transition(GameState.RESTORING);
            return;
        }
        if (s.stateTicks % 5 == 0) {
            int seconds = (int) ((total - s.stateTicks + Ticks.PER_SECOND - 1) / Ticks.PER_SECOND);
            for (Player p : s.viewers()) {
                p.sendActionBar(s.messages.get("results.returning", Messages.ph("seconds", seconds)));
            }
        }
    }

    private String nameOf(UUID id) {
        Participant p = s.participants.get(id);
        return p == null ? "?" : p.name();
    }

    private Map<UUID, StreakPolicy.Result> applyStatsAndStreaks() {
        Map<UUID, StreakPolicy.Result> streaks = new HashMap<>();
        if (s.options.testMode()) {
            return streaks;
        }
        long now = System.currentTimeMillis();
        String gameId = s.definition.id();
        for (int i = 0; i < s.finalRanking.size(); i++) {
            UUID id = s.finalRanking.get(i);
            int place = i + 1;
            Player online = Bukkit.getPlayer(id);
            ProfileData loaded = online == null ? null : s.core.profiles().getIfLoaded(id);
            if (loaded != null) {
                StatsRecorder.recordPlacement(loaded, gameId, place);
                streaks.put(id, StreakPolicy.complete(loaded, now, s.rewardSettings.streak()));
                s.core.profiles().markDirty(id);
            } else {
                // Offline or not yet loaded: the streak bonus cannot be shown, but stats persist.
                s.core.profiles().update(id, nameOf(id), data -> {
                    StatsRecorder.recordPlacement(data, gameId, place);
                    StreakPolicy.complete(data, now, s.rewardSettings.streak());
                });
            }
        }
        return streaks;
    }

    /** Reward Studio rewards of this match (none for tests, QA previews or matches that do not count). */
    private List<PlannedReward> planStudio() {
        if (s.options.testMode() || s.finalRanking.isEmpty() || s.core.studio() == null) {
            return List.of();
        }
        Map<UUID, String> names = new HashMap<>();
        Map<UUID, Integer> wins = new HashMap<>();
        Map<UUID, Integer> totalWins = new HashMap<>();
        for (UUID id : s.finalRanking) {
            names.put(id, nameOf(id));
            // milestones need the win count after this match: known for players whose profile is loaded
            ProfileData profile = s.core.profiles().getIfLoaded(id);
            if (profile != null) {
                ProfileData.GameStat stat = profile.games.get(s.definition.id());
                wins.put(id, stat == null ? 0 : stat.wins);
                totalWins.put(id, profile.wins);
            }
        }
        StudioPlanner.Input input = new StudioPlanner.Input(
                s.id(), s.definition.id(), s.arena.id(), s.finalRanking, names, s.participants.size(),
                s.rewardSettings.minParticipants(), wins, totalWins);
        return StudioPlanner.plan(input, s.core.studio().config(),
                new Random(s.seed ^ 0x2545F4914F6CDD1DL));
    }

    private List<PlannedReward> planRewards(Map<UUID, StreakPolicy.Result> streaks) {
        if (s.options.testMode() || s.finalRanking.isEmpty()) {
            return List.of();
        }
        Map<UUID, String> names = new HashMap<>();
        Map<UUID, Integer> bonus = new HashMap<>();
        List<UUID> mystery = new ArrayList<>();
        for (UUID id : s.finalRanking) {
            names.put(id, nameOf(id));
            StreakPolicy.Result r = streaks.get(id);
            if (r != null) {
                bonus.put(id, r.bonusPercent());
                if (r.mystery()) {
                    mystery.add(id);
                }
            }
        }
        RewardPlanner.Input input = new RewardPlanner.Input(s.id(), s.definition.id(), s.finalRanking, names,
                s.participants.size(), bonus, mystery);
        return RewardPlanner.plan(input, s.rewardSettings, new Random(s.seed ^ 0x5DEECE66DL));
    }

    /** Reward plan for display only (QA). Uses a six-player lobby so the real presentation is shown. */
    private List<PlannedReward> previewRewards() {
        if (s.finalRanking.isEmpty()) {
            return List.of();
        }
        Map<UUID, String> names = new HashMap<>();
        for (UUID id : s.finalRanking) {
            names.put(id, nameOf(id));
        }
        RewardPlanner.Input input = new RewardPlanner.Input(s.id(), s.definition.id(), s.finalRanking, names,
                Math.max(6, s.participants.size()), Map.of(), List.of());
        return RewardPlanner.plan(input, s.rewardSettings, new Random(s.seed ^ 0x5DEECE66DL));
    }

    List<PlannedReward> plan() {
        return plan;
    }
}
