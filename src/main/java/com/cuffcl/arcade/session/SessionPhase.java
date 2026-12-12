package com.cuffcl.arcade.session;

/** One lifecycle phase of a session. Phases are created per session and driven by its tick. */
interface SessionPhase {

    void enter();

    void tick();

    default void exit() {
    }
}
