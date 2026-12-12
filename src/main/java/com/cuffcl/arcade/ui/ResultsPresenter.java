package com.cuffcl.arcade.ui;

import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.fx.SoundIds;
import com.cuffcl.arcade.reward.PlannedReward;
import com.cuffcl.arcade.reward.RewardPlanner;
import com.cuffcl.arcade.reward.studio.StudioReward;
import com.cuffcl.arcade.session.GameSession;
import com.cuffcl.arcade.session.Participant;
import com.cuffcl.arcade.stats.StreakPolicy;
import com.cuffcl.arcade.ui.studio.StudioUi;
import com.cuffcl.arcade.util.Ticks;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/** Sends the end-of-match summary: podium, match stats and each player's personal rewards. */
public final class ResultsPresenter {

    private ResultsPresenter() {
    }

    public static void present(GameSession session, List<PlannedReward> plan, Map<UUID, StreakPolicy.Result> streaks) {
        Messages m = session.core().messages();
        List<UUID> ranking = session.finalRanking();
        List<Component> header = new ArrayList<>(m.lines("results.header", Messages.ph("game", session.displayName())));
        for (int i = 0; i < Math.min(3, ranking.size()); i++) {
            Participant p = session.participant(ranking.get(i));
            header.add(m.get("results.place-" + (i + 1), Messages.ph("player", p == null ? "?" : p.name())));
        }
        header.add(m.get("results.summary", Messages.ph("players", session.participants().size()),
                Messages.ph("duration", Ticks.formatDuration(session.elapsedSeconds() * Ticks.PER_SECOND))));
        String currencyName = session.core().config().current().rewards().currencyName();
        for (Player viewer : session.viewers()) {
            for (Component line : header) {
                viewer.sendMessage(line);
            }
            UUID id = viewer.getUniqueId();
            int place = ranking.indexOf(id) + 1;
            if (place > 0) {
                viewer.sendMessage(m.get("results.your-place", Messages.ph("place", place),
                        Messages.ph("total", ranking.size())));
            }
            PlannedReward total = RewardPlanner.totalFor(plan, id);
            if (!total.isEmpty()) {
                viewer.sendMessage(m.get("results.rewards-header"));
                if (total.currency() > 0) {
                    viewer.sendMessage(m.get("results.reward-currency",
                            Messages.ph("amount", InvitationBroadcaster.format(total.currency())),
                            Messages.ph("currency_name", currencyName)));
                }
                if (total.battlePassXp() > 0) {
                    viewer.sendMessage(m.get("results.reward-xp",
                            Messages.ph("amount", InvitationBroadcaster.format(total.battlePassXp()))));
                }
                if (total.tokens() > 0) {
                    viewer.sendMessage(m.get("results.reward-tokens", Messages.ph("amount", total.tokens())));
                }
                if (total.cosmetic()) {
                    viewer.sendMessage(m.get("results.reward-cosmetic"));
                }
                for (String encoded : total.studio()) {
                    try {
                        StudioReward r = StudioReward.decode(encoded);
                        String label = r.label().isEmpty() ? StudioUi.describeForPlayer(r) : r.label();
                        viewer.sendMessage(m.get("results.reward-studio", Messages.ph("reward", label)));
                    } catch (RuntimeException ex) {
                        // an unreadable entry is reported by the delivery, not here
                    }
                }
                session.core().sounds().play(viewer, SoundIds.REWARD);
                if (session.isTestSession()) {
                    viewer.sendMessage(m.get("results.qa-preview"));
                }
            } else if (session.isTestSession()) {
                viewer.sendMessage(m.get("results.test-session"));
            }
            StreakPolicy.Result streak = streaks.get(id);
            if (streak != null && streak.streak() > 0) {
                viewer.sendMessage(m.get(streak.mystery() ? "results.streak-mystery" : "results.streak",
                        Messages.ph("streak", streak.streak()), Messages.ph("bonus", streak.bonusPercent())));
            }
            viewer.sendMessage(m.get("results.footer"));
        }
        for (UUID id : ranking) {
            if (Bukkit.getPlayer(id) == null) {
                session.core().debug().log("Results not shown to offline player " + id);
            }
        }
    }
}
