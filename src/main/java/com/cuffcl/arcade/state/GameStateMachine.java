package com.cuffcl.arcade.state;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * Guards the session lifecycle. Every transition is validated against an explicit table so a
 * session can never, for example, start twice or skip player restoration.
 */
public final class GameStateMachine {

    private static final Map<GameState, Set<GameState>> TRANSITIONS = new EnumMap<>(GameState.class);

    static {
        allow(GameState.IDLE, GameState.QUEUEING, GameState.PREPARING, GameState.CLOSED);
        allow(GameState.QUEUEING, GameState.PREPARING, GameState.CLOSED);
        allow(GameState.PREPARING, GameState.LOADING, GameState.RESTORING, GameState.CLOSED);
        allow(GameState.LOADING, GameState.CINEMATIC, GameState.COUNTDOWN, GameState.RESTORING);
        allow(GameState.CINEMATIC, GameState.COUNTDOWN, GameState.RESTORING);
        allow(GameState.COUNTDOWN, GameState.RUNNING, GameState.RESTORING);
        allow(GameState.RUNNING, GameState.OVERTIME, GameState.FINISHING, GameState.RESTORING);
        allow(GameState.OVERTIME, GameState.FINISHING, GameState.RESTORING);
        allow(GameState.FINISHING, GameState.RESTORING);
        allow(GameState.RESTORING, GameState.CLOSED);
        allow(GameState.CLOSED);
    }

    private GameState state = GameState.IDLE;
    private final List<GameState> history = new ArrayList<>();
    private BiConsumer<GameState, GameState> listener = (from, to) -> { };

    public GameStateMachine() {
        history.add(state);
    }

    private static void allow(GameState from, GameState... targets) {
        Set<GameState> set = EnumSet.noneOf(GameState.class);
        Collections.addAll(set, targets);
        TRANSITIONS.put(from, set);
    }

    public static boolean isLegal(GameState from, GameState to) {
        return TRANSITIONS.getOrDefault(from, Set.of()).contains(to);
    }

    public GameState state() {
        return state;
    }

    public boolean is(GameState candidate) {
        return state == candidate;
    }

    public boolean canTransition(GameState to) {
        return isLegal(state, to);
    }

    /** Performs a transition or throws {@link IllegalStateTransitionException}. */
    public void transition(GameState to) {
        if (!isLegal(state, to)) {
            throw new IllegalStateTransitionException(state, to);
        }
        GameState from = state;
        state = to;
        history.add(to);
        listener.accept(from, to);
    }

    /** Performs a transition when legal and reports whether it happened. */
    public boolean tryTransition(GameState to) {
        if (!isLegal(state, to)) {
            return false;
        }
        transition(to);
        return true;
    }

    public List<GameState> history() {
        return Collections.unmodifiableList(history);
    }

    public void onTransition(BiConsumer<GameState, GameState> listener) {
        this.listener = listener == null ? (from, to) -> { } : listener;
    }
}
