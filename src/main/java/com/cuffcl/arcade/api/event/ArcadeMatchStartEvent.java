package com.cuffcl.arcade.api.event;

import com.cuffcl.arcade.api.SessionView;
import org.bukkit.event.HandlerList;

/** Fired on GO, the tick gameplay starts. */
public final class ArcadeMatchStartEvent extends ArcadeSessionEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    public ArcadeMatchStartEvent(SessionView session) {
        super(session);
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
