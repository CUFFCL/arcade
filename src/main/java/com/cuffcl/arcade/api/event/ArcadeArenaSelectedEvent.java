package com.cuffcl.arcade.api.event;

import com.cuffcl.arcade.api.SessionView;
import org.bukkit.event.HandlerList;

/** The queue closed and the arena for this match is now fixed (chosen automatically or set by staff). Fired on the main thread. */
public final class ArcadeArenaSelectedEvent extends ArcadeSessionEvent {

    private static final HandlerList HANDLERS = new HandlerList();
    private final String arenaId;
    private final int players;
    private final boolean automatic;

    public ArcadeArenaSelectedEvent(SessionView session, String arenaId, int players, boolean automatic) {
        super(session);
        this.arenaId = arenaId;
        this.players = players;
        this.automatic = automatic;
    }

    /** The arena the match is played on. */
    public String arenaId() {
        return arenaId;
    }

    /** Players locked in. */
    public int players() {
        return players;
    }

    /** True when the Smart Arena system chose it, false when staff set it. */
    public boolean automatic() {
        return automatic;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
