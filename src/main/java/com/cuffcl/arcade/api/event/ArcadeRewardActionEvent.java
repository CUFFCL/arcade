package com.cuffcl.arcade.api.event;

import java.util.Map;
import java.util.UUID;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/**
 * A Reward Studio "custom action" was earned (or tested). Listen for this from another plugin, or
 * from Skript with an addon that can listen to plugin events, and call {@link #handled()} once the
 * action really ran: an action nobody handles is recorded as failed. Fired on the main thread.
 */
public final class ArcadeRewardActionEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();
    private final String action;
    private final Map<String, String> params;
    private final UUID playerId;
    private final String playerName;
    private final String gameId;
    private final String matchId;
    private final int placement;
    private final boolean test;
    private boolean handled;

    public ArcadeRewardActionEvent(String action, Map<String, String> params, UUID playerId, String playerName, String gameId,
                                   String matchId, int placement, boolean test) {
        this.action = action;
        this.params = Map.copyOf(params);
        this.playerId = playerId;
        this.playerName = playerName;
        this.gameId = gameId;
        this.matchId = matchId;
        this.placement = placement;
        this.test = test;
    }

    /** The action id configured in the Reward Studio. */
    public String action() {
        return action;
    }

    public Map<String, String> params() {
        return params;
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

    /** 1 for the winner. */
    public int placement() {
        return placement;
    }

    /** A test from the Reward Studio: do the visible part, but grant nothing real if you can tell. */
    public boolean isTest() {
        return test;
    }

    /** Tells the arcade the action ran. */
    public void handled() {
        this.handled = true;
    }

    public boolean isHandled() {
        return handled;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
