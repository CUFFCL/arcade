package com.cuffcl.arcade.api.event;

import com.cuffcl.arcade.api.SessionView;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;

/** Fired before a player joins an event queue. Cancel to deny, optionally with a reason. */
public final class ArcadeQueueJoinEvent extends ArcadeSessionEvent implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;
    private boolean cancelled;
    private Component denyReason;

    public ArcadeQueueJoinEvent(SessionView session, Player player) {
        super(session);
        this.player = player;
    }

    public Player player() {
        return player;
    }

    public Component denyReason() {
        return denyReason;
    }

    public void deny(Component reason) {
        this.cancelled = true;
        this.denyReason = reason;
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
