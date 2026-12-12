package com.cuffcl.arcade.api.event;

import com.cuffcl.arcade.api.SessionView;
import org.bukkit.event.Event;

/** Base class of arcade lifecycle events. All are fired on the main thread. */
public abstract class ArcadeSessionEvent extends Event {

    private final SessionView session;

    protected ArcadeSessionEvent(SessionView session) {
        this.session = session;
    }

    public SessionView session() {
        return session;
    }
}
