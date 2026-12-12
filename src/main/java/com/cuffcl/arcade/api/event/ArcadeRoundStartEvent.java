package com.cuffcl.arcade.api.event;

import com.cuffcl.arcade.api.SessionView;
import org.bukkit.event.HandlerList;

/** A new round started in a game that plays in rounds (Hot Potato, Pulse Tiles, Rift Run). Fired on the main thread. */
public final class ArcadeRoundStartEvent extends ArcadeSessionEvent {

    private static final HandlerList HANDLERS = new HandlerList();
    private final int round;

    public ArcadeRoundStartEvent(SessionView session, int round) {
        super(session);
        this.round = round;
    }

    /** The round number, from 1. */
    public int round() {
        return round;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
