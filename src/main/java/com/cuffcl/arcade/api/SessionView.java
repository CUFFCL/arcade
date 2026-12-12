package com.cuffcl.arcade.api;

import com.cuffcl.arcade.state.GameState;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Read-only view of a running arcade event for other plugins. */
public interface SessionView {

    /** Unique id of this match. */
    String id();

    /** Short human friendly id, e.g. {@code HP-7F3A}. */
    String shortId();

    String gameId();

    String gameDisplayName();

    String arenaId();

    GameState state();

    /** Players queued while the invitation is open. */
    Set<UUID> queued();

    /** Frozen participant list (empty while queueing). */
    Set<UUID> participants();

    List<UUID> alive();

    /** Seconds until the queue closes, or -1 when not queueing. */
    int secondsUntilStart();

    /** Seconds since GO, or 0 when not started. */
    long elapsedSeconds();

    boolean isTestSession();
}
