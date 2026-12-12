package com.cuffcl.arcade.state;

/** Thrown when a session attempts a lifecycle transition that is not allowed. */
public final class IllegalStateTransitionException extends IllegalStateException {

    private static final long serialVersionUID = 1L;

    private final GameState from;
    private final GameState to;

    public IllegalStateTransitionException(GameState from, GameState to) {
        super("Illegal session state transition " + from + " -> " + to);
        this.from = from;
        this.to = to;
    }

    public GameState from() {
        return from;
    }

    public GameState to() {
        return to;
    }
}
