package com.cuffcl.arcade.api.event;

import com.cuffcl.arcade.api.SessionView;
import java.util.UUID;
import org.bukkit.event.HandlerList;

/** A match finished with a winner. Fired once, before rewards are paid. Fired on the main thread. */
public final class ArcadePlayerWinEvent extends ArcadeSessionEvent {

    private static final HandlerList HANDLERS = new HandlerList();
    private final UUID winnerId;
    private final String winnerName;
    private final int players;

    public ArcadePlayerWinEvent(SessionView session, UUID winnerId, String winnerName, int players) {
        super(session);
        this.winnerId = winnerId;
        this.winnerName = winnerName;
        this.players = players;
    }

    /** The winner. */
    public UUID winnerId() {
        return winnerId;
    }

    /** Their name. */
    public String winnerName() {
        return winnerName;
    }

    /** Players who started the match. */
    public int players() {
        return players;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
