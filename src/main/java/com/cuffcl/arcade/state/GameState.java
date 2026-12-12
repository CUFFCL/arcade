package com.cuffcl.arcade.state;

/** Explicit lifecycle states of a single arcade event/session. */
public enum GameState {
    IDLE,
    QUEUEING,
    PREPARING,
    LOADING,
    CINEMATIC,
    COUNTDOWN,
    RUNNING,
    OVERTIME,
    FINISHING,
    RESTORING,
    CLOSED;

    /** True once the participant list is frozen and players are (being) moved into the arena. */
    public boolean hasFrozenParticipants() {
        return ordinal() >= PREPARING.ordinal() && this != CLOSED;
    }

    /** True while players are physically inside the arena with arena state applied. */
    public boolean isInArena() {
        return ordinal() >= LOADING.ordinal() && ordinal() <= FINISHING.ordinal();
    }

    /** True while gameplay mechanics are live. */
    public boolean isPlaying() {
        return this == RUNNING || this == OVERTIME;
    }

    public boolean isTerminal() {
        return this == CLOSED;
    }
}
