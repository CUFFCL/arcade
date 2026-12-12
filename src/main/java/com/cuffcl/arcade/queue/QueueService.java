package com.cuffcl.arcade.queue;

import com.cuffcl.arcade.ArcadeCore;
import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.fx.SoundIds;
import com.cuffcl.arcade.game.GameRegistry;
import com.cuffcl.arcade.scheduler.EventScheduler;
import com.cuffcl.arcade.session.GameSession;
import com.cuffcl.arcade.state.GameState;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

/** Player entry points for joining and leaving events, with spam protection. */
public final class QueueService {

    private static final long JOIN_COOLDOWN_MILLIS = 750;

    private final ArcadeCore core;
    private final JoinValidator validator;
    private final EventScheduler scheduler;
    private final Map<UUID, Long> lastAttempt = new HashMap<>();

    public QueueService(ArcadeCore core, JoinValidator validator, EventScheduler scheduler) {
        this.core = core;
        this.validator = validator;
        this.scheduler = scheduler;
    }

    /** Joins the open event, optionally of a specific game. */
    public void join(Player player, String gameId) {
        long now = System.currentTimeMillis();
        Long previous = lastAttempt.put(player.getUniqueId(), now);
        if (previous != null && now - previous < JOIN_COOLDOWN_MILLIS) {
            return;
        }
        Messages m = core.messages();
        GameSession current = core.sessions().sessionOf(player);
        if (current != null) {
            player.sendMessage(m.prefixed(current.isQueued(player.getUniqueId()) ? "join.already-queued" : "join.already-playing",
                    Messages.ph("game", current.displayName())));
            return;
        }
        String normalized = gameId == null ? null : GameRegistry.normalize(gameId);
        Optional<GameSession> open = core.sessions().openQueue(normalized);
        if (open.isEmpty()) {
            Optional<GameSession> running = core.sessions().all().stream()
                    .filter(s -> normalized == null || s.definition().id().equals(normalized))
                    .filter(s -> s.state() != GameState.CLOSED)
                    .findFirst();
            if (normalized != null && core.sessions().openQueue(null).isPresent()) {
                player.sendMessage(m.prefixed("join.other-game-open",
                        Messages.ph("game", core.sessions().openQueue(null).get().displayName())));
            } else if (running.isPresent()) {
                // the queue filled up (or closed) and the match is under way: say so instead of "no event"
                player.sendMessage(m.prefixed("join.in-progress", Messages.ph("game", running.get().displayName())));
            } else {
                player.sendMessage(noneOpen());
            }
            core.sounds().play(player, SoundIds.UI_ERROR);
            return;
        }
        Optional<Component> denied = validator.deny(player);
        if (denied.isPresent()) {
            player.sendMessage(denied.get());
            core.sounds().play(player, SoundIds.UI_ERROR);
            return;
        }
        GameSession session = open.get();
        switch (session.join(player)) {
            case JOINED -> player.sendMessage(m.prefixed("join.joined", Messages.ph("game", session.displayName()),
                    Messages.ph("joined", session.queued().size()), Messages.ph("max", session.maxPlayers()),
                    Messages.ph("seconds", session.secondsUntilStart())));
            case ALREADY_QUEUED -> player.sendMessage(m.prefixed("join.already-queued",
                    Messages.ph("game", session.displayName())));
            case FULL -> player.sendMessage(m.prefixed("queue.full", Messages.ph("game", session.displayName())));
            case NOT_OPEN -> player.sendMessage(noneOpen());
            case DENIED -> core.sounds().play(player, SoundIds.UI_ERROR);
        }
    }

    public void leave(Player player) {
        GameSession session = core.sessions().sessionOf(player);
        Messages m = core.messages();
        if (session == null || !session.leave(player)) {
            player.sendMessage(m.prefixed("leave.not-in-event"));
            return;
        }
        player.sendMessage(m.prefixed("leave.left", Messages.ph("game", session.displayName())));
    }

    public void forget(UUID playerId) {
        lastAttempt.remove(playerId);
    }

    private Component noneOpen() {
        return scheduler.automaticEnabled()
                ? core.messages().prefixed("join.none-open", Messages.ph("minutes", scheduler.minutesUntilNext()))
                : core.messages().prefixed("join.none-open-paused");
    }
}
