package com.cuffcl.arcade.api.event;

import com.cuffcl.arcade.api.SessionView;
import java.util.List;
import java.util.UUID;
import org.bukkit.event.HandlerList;

/** Fired when a match ends, with the final ranking (best first). Cancelled events have no ranking. */
public final class ArcadeMatchEndEvent extends ArcadeSessionEvent {

    /** How the match ended. */
    public enum Outcome { COMPLETED, CANCELLED, ERROR }

    private static final HandlerList HANDLERS = new HandlerList();

    private final List<UUID> ranking;
    private final Outcome outcome;

    public ArcadeMatchEndEvent(SessionView session, List<UUID> ranking, Outcome outcome) {
        super(session);
        this.ranking = List.copyOf(ranking);
        this.outcome = outcome;
    }

    public List<UUID> ranking() {
        return ranking;
    }

    public Outcome outcome() {
        return outcome;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
