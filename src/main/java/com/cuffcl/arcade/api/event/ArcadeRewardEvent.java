package com.cuffcl.arcade.api.event;

import java.util.UUID;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/**
 * Reward events. {@link Earned} fires once per reward slot before it is paid and can be cancelled;
 * {@link Delivered} fires after each delivery attempt with its result. Main thread.
 */
public abstract class ArcadeRewardEvent extends Event {

    private final UUID playerId;
    private final String playerName;
    private final String gameId;
    private final String matchId;
    private final String slot;

    protected ArcadeRewardEvent(UUID playerId, String playerName, String gameId, String matchId, String slot) {
        this.playerId = playerId;
        this.playerName = playerName;
        this.gameId = gameId;
        this.matchId = matchId;
        this.slot = slot;
    }

    public UUID playerId() {
        return playerId;
    }

    public String playerName() {
        return playerName;
    }

    public String gameId() {
        return gameId;
    }

    public String matchId() {
        return matchId;
    }

    /** The reward slot, e.g. {@code participation}, {@code placement:1} or {@code studio:g:win:ab12cd}. */
    public String slot() {
        return slot;
    }

    /** A reward was earned and is about to be paid. Cancel to withhold it (it is then never paid). */
    public static final class Earned extends ArcadeRewardEvent implements Cancellable {

        private static final HandlerList HANDLERS = new HandlerList();
        private boolean cancelled;

        public Earned(UUID playerId, String playerName, String gameId, String matchId, String slot) {
            super(playerId, playerName, gameId, matchId, slot);
        }

        @Override
        public boolean isCancelled() {
            return cancelled;
        }

        @Override
        public void setCancelled(boolean cancel) {
            this.cancelled = cancel;
        }

        @Override
        public HandlerList getHandlers() {
            return HANDLERS;
        }

        public static HandlerList getHandlerList() {
            return HANDLERS;
        }
    }

    /** A delivery attempt finished. */
    public static final class Delivered extends ArcadeRewardEvent {

        private static final HandlerList HANDLERS = new HandlerList();
        private final String result;

        public Delivered(UUID playerId, String playerName, String gameId, String matchId, String slot, String result) {
            super(playerId, playerName, gameId, matchId, slot);
            this.result = result;
        }

        /** {@code DELIVERED}, {@code WAITING} (kept until the player is home or has room) or {@code FAILED}. */
        public String result() {
            return result;
        }

        public boolean success() {
            return "DELIVERED".equals(result);
        }

        @Override
        public HandlerList getHandlers() {
            return HANDLERS;
        }

        public static HandlerList getHandlerList() {
            return HANDLERS;
        }
    }
}
