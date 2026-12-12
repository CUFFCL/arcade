package com.cuffcl.arcade.api.event;

import com.cuffcl.arcade.api.SessionView;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;

/** A player left an event queue before it closed (command, disconnect or world change). Fired on the main thread. */
public final class ArcadeQueueLeaveEvent extends ArcadeSessionEvent {

    private static final HandlerList HANDLERS = new HandlerList();
    private final Player player;

    public ArcadeQueueLeaveEvent(SessionView session, Player player) {
        super(session);
        this.player = player;
    }

    /** The player who left. */
    public Player player() {
        return player;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
