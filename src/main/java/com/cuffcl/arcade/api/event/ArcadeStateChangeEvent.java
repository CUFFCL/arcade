package com.cuffcl.arcade.api.event;

import com.cuffcl.arcade.api.SessionView;
import com.cuffcl.arcade.state.GameState;
import org.bukkit.event.HandlerList;

/** Fired after every session state transition. */
public final class ArcadeStateChangeEvent extends ArcadeSessionEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final GameState from;
    private final GameState to;

    public ArcadeStateChangeEvent(SessionView session, GameState from, GameState to) {
        super(session);
        this.from = from;
        this.to = to;
    }

    public GameState from() {
        return from;
    }

    public GameState to() {
        return to;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
