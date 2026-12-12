package com.cuffcl.arcade.api.event;

import com.cuffcl.arcade.api.SessionView;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;

/** Fired before an event invitation is broadcast. Cancelling suppresses the broadcast only. */
public final class ArcadeInviteEvent extends ArcadeSessionEvent implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private boolean cancelled;

    public ArcadeInviteEvent(SessionView session) {
        super(session);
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
