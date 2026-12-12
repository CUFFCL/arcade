package com.cuffcl.arcade.state;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class GameStateMachineTest {

    @Test
    void fullHappyPathIsLegal() {
        GameStateMachine m = new GameStateMachine();
        List<String> seen = new ArrayList<>();
        m.onTransition((from, to) -> seen.add(from + ">" + to));
        for (GameState s : List.of(GameState.QUEUEING, GameState.PREPARING, GameState.LOADING, GameState.CINEMATIC,
                GameState.COUNTDOWN, GameState.RUNNING, GameState.OVERTIME, GameState.FINISHING, GameState.RESTORING,
                GameState.CLOSED)) {
            m.transition(s);
        }
        assertEquals(GameState.CLOSED, m.state());
        assertEquals(10, seen.size());
        assertEquals(11, m.history().size());
    }

    @Test
    void cinematicIsOptional() {
        GameStateMachine m = new GameStateMachine();
        m.transition(GameState.QUEUEING);
        m.transition(GameState.PREPARING);
        m.transition(GameState.LOADING);
        m.transition(GameState.COUNTDOWN);
        m.transition(GameState.RUNNING);
        m.transition(GameState.FINISHING);
        assertEquals(GameState.FINISHING, m.state());
    }

    @Test
    void cannotStartTwiceOrSkipRestoration() {
        GameStateMachine m = new GameStateMachine();
        m.transition(GameState.QUEUEING);
        m.transition(GameState.PREPARING);
        assertThrows(IllegalStateTransitionException.class, () -> m.transition(GameState.PREPARING));
        assertThrows(IllegalStateTransitionException.class, () -> m.transition(GameState.RUNNING));
        m.transition(GameState.LOADING);
        assertThrows(IllegalStateTransitionException.class, () -> m.transition(GameState.CLOSED));
        assertFalse(m.tryTransition(GameState.QUEUEING));
        assertTrue(m.tryTransition(GameState.RESTORING));
        assertTrue(m.tryTransition(GameState.CLOSED));
    }

    @Test
    void cancelledQueueClosesDirectly() {
        GameStateMachine m = new GameStateMachine();
        m.transition(GameState.QUEUEING);
        assertTrue(m.canTransition(GameState.CLOSED));
        m.transition(GameState.CLOSED);
        assertTrue(m.state().isTerminal());
    }

    @ParameterizedTest
    @EnumSource(GameState.class)
    void closedIsTerminal(GameState target) {
        assertFalse(GameStateMachine.isLegal(GameState.CLOSED, target));
    }

    @ParameterizedTest
    @EnumSource(value = GameState.class, names = {"LOADING", "CINEMATIC", "COUNTDOWN", "RUNNING", "OVERTIME", "FINISHING"})
    void everyInArenaStateCanBeAborted(GameState state) {
        assertTrue(GameStateMachine.isLegal(state, GameState.RESTORING), state + " must allow restoring");
    }

    @Test
    void phasePredicates() {
        assertTrue(GameState.RUNNING.isPlaying());
        assertTrue(GameState.OVERTIME.isPlaying());
        assertFalse(GameState.COUNTDOWN.isPlaying());
        assertTrue(GameState.LOADING.isInArena());
        assertFalse(GameState.RESTORING.isInArena());
        assertTrue(GameState.PREPARING.hasFrozenParticipants());
        assertFalse(GameState.QUEUEING.hasFrozenParticipants());
    }
}
