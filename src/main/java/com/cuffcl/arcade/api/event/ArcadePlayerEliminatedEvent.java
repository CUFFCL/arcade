package com.cuffcl.arcade.api.event;

import com.cuffcl.arcade.api.SessionView;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;

/** Fired after a participant was eliminated. */
public final class ArcadePlayerEliminatedEvent extends ArcadeSessionEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;
    private final String cause;
    private final int remaining;

    public ArcadePlayerEliminatedEvent(SessionView session, Player player, String cause, int remaining) {
        super(session);
        this.player = player;
        this.cause = cause;
        this.remaining = remaining;
    }

    public Player player() {
        return player;
    }

    /** Game specific cause key, e.g. {@code exploded}. */
    public String cause() {
        return cause;
    }

    public int remaining() {
        return remaining;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
