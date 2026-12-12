package com.cuffcl.arcade.game.games.simonsays.challenge;

import java.util.List;

/** What the player must do (for real commands) or must not do (for decoys). */
public sealed interface Requirement {

    /** A single parameterised action. */
    record Single(Step step) implements Requirement { }

    /** Every part must be satisfied (e.g. "LOOK UP AND JUMP"). Parts never share a channel. */
    record All(List<Step> steps) implements Requirement {
        public All {
            steps = List.copyOf(steps);
        }
    }

    /** Parts must happen in this order (e.g. "JUMP THEN SNEAK"). */
    record Sequence(List<Step> steps) implements Requirement {
        public Sequence {
            steps = List.copyOf(steps);
        }
    }

    /** Keep sneaking until the bell rings at {@code bellTick} ticks after the window opens. */
    record SneakUntilBell(int bellTick) implements Requirement { }

    /** Do not move until the green cue at {@code cueTick} ticks after the window opens. */
    record StillUntilCue(int cueTick) implements Requirement { }

    /** Move while the tone plays ({@code from}..{@code to}), then stand still until the deadline. */
    record MoveWhileTone(int from, int to) implements Requirement { }

    /** Move, then freeze for the final part of the window. */
    record MoveThenFreeze(int freezeTicks) implements Requirement { }

    /** No action needed; only updates Simon's memory (e.g. "REMEMBER RED"). */
    record Remember() implements Requirement { }
}
