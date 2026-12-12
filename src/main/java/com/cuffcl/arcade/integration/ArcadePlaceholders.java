package com.cuffcl.arcade.integration;

import com.cuffcl.arcade.ArcadeCore;
import com.cuffcl.arcade.scheduler.EventScheduler;
import com.cuffcl.arcade.session.GameSession;
import com.cuffcl.arcade.stats.StreakPolicy;
import com.cuffcl.arcade.storage.ProfileData;
import java.util.Optional;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;

/**
 * PlaceholderAPI expansion ({@code %arcade_<name>%}). Only loaded when PlaceholderAPI is present.
 * Placeholders: current_event, current_event_id, event_countdown, event_joined, next_event,
 * next_event_minutes, wins, games, top3, streak, tokens.
 */
public final class ArcadePlaceholders extends PlaceholderExpansion {

    private final ArcadeCore core;
    private final EventScheduler scheduler;

    public ArcadePlaceholders(ArcadeCore core, EventScheduler scheduler) {
        this.core = core;
        this.scheduler = scheduler;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "arcade";
    }

    @Override
    public @NotNull String getAuthor() {
        return "CUFFCL";
    }

    @Override
    public @NotNull String getVersion() {
        return core.plugin().getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, @NotNull String params) {
        Optional<GameSession> open = core.sessions().openQueue(null);
        switch (params) {
            case "current_event":
                return open.map(GameSession::displayName).orElse("");
            case "current_event_id":
                return open.map(GameSession::gameId).orElse("");
            case "event_countdown":
                return open.map(s -> String.valueOf(s.secondsUntilStart())).orElse("");
            case "event_joined":
                return open.map(s -> String.valueOf(s.queued().size())).orElse("0");
            case "next_event":
                return scheduler.forcedNext() == null ? "" : scheduler.forcedNext();
            case "next_event_minutes":
                return scheduler.automaticEnabled() ? String.valueOf(scheduler.minutesUntilNext()) : "off";
            default:
                break;
        }
        if (player == null) {
            return null;
        }
        ProfileData data = core.profiles().getIfLoaded(player.getUniqueId());
        if (data == null) {
            return "";
        }
        return switch (params) {
            case "wins" -> String.valueOf(data.wins);
            case "games" -> String.valueOf(data.gamesPlayed);
            case "top3" -> String.valueOf(data.top3);
            case "streak" -> String.valueOf(StreakPolicy.current(data, System.currentTimeMillis(),
                    core.config().current().rewards().streak()));
            case "tokens" -> String.valueOf(data.tokens);
            default -> null;
        };
    }
}
