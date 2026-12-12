package com.cuffcl.arcade.game.simonsays;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.cuffcl.arcade.game.ColorZone;
import com.cuffcl.arcade.game.games.simonsays.challenge.ChallengeEvaluator;
import com.cuffcl.arcade.game.games.simonsays.challenge.ChallengeEvaluator.Outcome;
import com.cuffcl.arcade.game.games.simonsays.challenge.InputLog;
import com.cuffcl.arcade.game.games.simonsays.challenge.Requirement;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonAction;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonChallenge;
import com.cuffcl.arcade.game.games.simonsays.challenge.Step;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class SimonEvaluatorTest {

    private static final long OPEN = 100;
    private static final long DEADLINE = 160;
    private static final int GRACE = 8;
    private final SimonTestKit.FakeArena arena = new SimonTestKit.FakeArena();

    private static SimonChallenge real(Requirement r) {
        return new SimonChallenge(true, SimonChallenge.SIMON_PREFIX, "X", List.of("simon_says"), r, 60, 1, "x",
                null, 0, null, 0);
    }

    private static SimonChallenge decoy(Requirement r) {
        return new SimonChallenge(false, "", "X", List.of("jump"), r, 60, 1, "x", null, 0, null, 0);
    }

    private static Requirement single(SimonAction a) {
        return new Requirement.Single(Step.of(a));
    }

    private Outcome eval(SimonChallenge c, InputLog log) {
        return ChallengeEvaluator.evaluate(c, log, OPEN, DEADLINE, GRACE, arena);
    }

    private static SimonTestKit.Script script() {
        return new SimonTestKit.Script(new SimonTestKit.Body());
    }

    @Test
    void realJumpMustBePerformed() {
        SimonChallenge c = real(single(SimonAction.JUMP));
        assertEquals(Outcome.FAIL, eval(c, script().render(95, DEADLINE)));
        assertEquals(Outcome.PASS, eval(c, script().event(120, InputLog.Input.JUMP).render(95, DEADLINE)));
        assertEquals(Outcome.FAIL, eval(c, script().event(170, InputLog.Input.JUMP).render(95, 175)), "too late");
        assertEquals(Outcome.FAIL, eval(c, script().event(90, InputLog.Input.JUMP).render(85, DEADLINE)), "before the command");
    }

    @Test
    void standingOnTheCornerOfTheMarkerGlassCountsAsOnTheMarker() {
        // The marker (0, 64, -12) is a square glass disc reaching 2.5 along each axis; its corner
        // is 3.5 from the centre. A player visibly on the glass is on the marker.
        SimonChallenge enter = real(single(SimonAction.ENTER_MARKER));
        assertEquals(Outcome.PASS, eval(enter, script().at(OPEN + 3, b -> {
            b.x = 2.4;
            b.z = -12 + 2.4;
        }).render(95, DEADLINE)), "corner of the glass");
        assertEquals(Outcome.FAIL, eval(enter, script().at(OPEN + 3, b -> {
            b.x = 2.7;
            b.z = -12;
        }).render(95, DEADLINE)), "just off the glass");
        SimonChallenge leave = real(single(SimonAction.LEAVE_MARKER));
        assertEquals(Outcome.FAIL, eval(leave, script().at(OPEN - 2, b -> {
            b.x = 2.4;
            b.z = -12 - 2.4;
        }).render(95, DEADLINE)), "still on the corner of the glass");
    }

    @Test
    void fakeJumpMustBeIgnored() {
        SimonChallenge c = decoy(single(SimonAction.JUMP));
        assertEquals(Outcome.PASS, eval(c, script().render(95, DEADLINE)));
        assertEquals(Outcome.FAIL, eval(c, script().event(110, InputLog.Input.JUMP).render(95, DEADLINE)));
    }

    @Test
    void twiceNeedsTwoEvents() {
        SimonChallenge c = real(new Requirement.Single(Step.times(SimonAction.SNEAK, 2)));
        assertEquals(Outcome.FAIL, eval(c, script().event(110, InputLog.Input.SNEAK_PRESS).render(95, DEADLINE)));
        assertEquals(Outcome.PASS, eval(c, script().event(110, InputLog.Input.SNEAK_PRESS)
                .event(118, InputLog.Input.SNEAK_PRESS).render(95, DEADLINE)));
    }

    @Test
    void standStillAllowsReactionGraceButNoMovementAfter() {
        SimonChallenge c = real(single(SimonAction.STAND_STILL));
        assertEquals(Outcome.PASS, eval(c, script().render(95, DEADLINE)));
        assertEquals(Outcome.PASS, eval(c, script().at(OPEN + 3, b -> b.x += 3).render(95, DEADLINE)),
                "stopping within the grace period is fine");
        assertEquals(Outcome.FAIL, eval(c, script().at(OPEN + 30, b -> b.x += 1).render(95, DEADLINE)));
        assertEquals(Outcome.FAIL, eval(c, script().event(OPEN + 30, InputLog.Input.JUMP).render(95, DEADLINE)));
        assertEquals(Outcome.PASS, eval(c, script().at(OPEN + 30, b -> b.x += 0.2).render(95, DEADLINE)), "tiny drift ok");
    }

    @Test
    void stillnessDecoyCanNeverBeFailed() {
        SimonChallenge c = decoy(single(SimonAction.STAND_STILL));
        assertEquals(Outcome.PASS, eval(c, script().render(95, DEADLINE)));
        assertEquals(Outcome.PASS, eval(c, script().at(OPEN + 20, b -> b.x += 5).render(95, DEADLINE)));
    }

    @Test
    void lookDirections() {
        assertEquals(Outcome.PASS, eval(real(single(SimonAction.LOOK_UP)), script().at(OPEN + 5, b -> b.pitch = -80).render(95, DEADLINE)));
        assertEquals(Outcome.FAIL, eval(real(single(SimonAction.LOOK_UP)), script().at(OPEN + 5, b -> b.pitch = -20).render(95, DEADLINE)));
        assertEquals(Outcome.PASS, eval(real(single(SimonAction.LOOK_DOWN)), script().at(OPEN + 5, b -> b.pitch = 80).render(95, DEADLINE)));
        assertEquals(Outcome.PASS, eval(real(single(SimonAction.LOOK_RIGHT)), script().at(OPEN + 5, b -> b.yaw += 90).render(95, DEADLINE)));
        assertEquals(Outcome.FAIL, eval(real(single(SimonAction.LOOK_RIGHT)), script().at(OPEN + 5, b -> b.yaw -= 90).render(95, DEADLINE)));
        assertEquals(Outcome.PASS, eval(real(single(SimonAction.LOOK_LEFT)), script().at(OPEN + 5, b -> b.yaw -= 90).render(95, DEADLINE)));
        assertEquals(Outcome.PASS, eval(real(single(SimonAction.TURN_AROUND)), script().at(OPEN + 5, b -> b.yaw += 170).render(95, DEADLINE)));
        assertEquals(Outcome.FAIL, eval(real(single(SimonAction.TURN_AROUND)), script().at(OPEN + 5, b -> b.yaw += 90).render(95, DEADLINE)));
    }

    @Test
    void stateDecoysOnlyFailWhenThePlayerChangedState() {
        SimonChallenge lookUp = decoy(single(SimonAction.LOOK_UP));
        SimonTestKit.Body alreadyUp = new SimonTestKit.Body();
        alreadyUp.pitch = -80;
        assertEquals(Outcome.PASS, eval(lookUp, new SimonTestKit.Script(alreadyUp).render(95, DEADLINE)),
                "already looking up is not obeying");
        assertEquals(Outcome.FAIL, eval(lookUp, script().at(OPEN + 5, b -> b.pitch = -80).render(95, DEADLINE)));
    }

    @Test
    void zoneCommands() {
        SimonChallenge standOnRed = real(new Requirement.Single(Step.color(SimonAction.STAND_ON, ColorZone.RED)));
        assertEquals(Outcome.FAIL, eval(standOnRed, script().render(95, DEADLINE)));
        assertEquals(Outcome.PASS, eval(standOnRed, script().at(OPEN + 30, b -> {
            b.x = 7.5;
            b.z = 7.5;
        }).render(95, DEADLINE)));
        assertEquals(Outcome.FAIL, eval(standOnRed, script().at(OPEN + 30, b -> {
            b.x = -7.5;
            b.z = 7.5;
        }).render(95, DEADLINE)), "blue is not red");
        SimonChallenge stayOffBlue = real(new Requirement.Single(Step.color(SimonAction.STAY_OFF, ColorZone.BLUE)));
        SimonTestKit.Body onBlue = new SimonTestKit.Body();
        onBlue.x = -7.5;
        onBlue.z = 7.5;
        assertEquals(Outcome.FAIL, eval(stayOffBlue, new SimonTestKit.Script(onBlue).render(95, DEADLINE)));
        assertEquals(Outcome.PASS, eval(stayOffBlue, new SimonTestKit.Script(onBlue).at(OPEN + 20, b -> b.x = 0).render(95, DEADLINE)));
    }

    @Test
    void centreEdgeAndCircle() {
        assertEquals(Outcome.PASS, eval(real(single(SimonAction.GO_CENTER)), script().at(OPEN + 10, b -> b.x = 0.5).render(95, DEADLINE)));
        assertEquals(Outcome.FAIL, eval(real(single(SimonAction.GO_EDGE)), script().render(95, DEADLINE)));
        assertEquals(Outcome.PASS, eval(real(single(SimonAction.GO_EDGE)), script().at(OPEN + 10, b -> b.x = 14).render(95, DEADLINE)));
        assertEquals(Outcome.PASS, eval(real(single(SimonAction.ENTER_CIRCLE)), script().render(95, DEADLINE)));
        assertEquals(Outcome.FAIL, eval(real(single(SimonAction.LEAVE_CIRCLE)), script().render(95, DEADLINE)));
        assertEquals(Outcome.PASS, eval(real(single(SimonAction.OUTSIDE_RING)), script().at(OPEN + 10, b -> b.x = 6).render(95, DEADLINE)));
    }

    @Test
    void slotsAndClicks() {
        SimonChallenge slot3 = real(new Requirement.Single(Step.slot(3)));
        assertEquals(Outcome.PASS, eval(slot3, script().at(OPEN + 5, b -> b.slot = 2).render(95, DEADLINE)));
        assertEquals(Outcome.FAIL, eval(slot3, script().at(OPEN + 5, b -> b.slot = 3).render(95, DEADLINE)));
        assertEquals(Outcome.PASS, eval(real(single(SimonAction.RIGHT_CLICK)),
                script().event(OPEN + 5, InputLog.Input.RIGHT_CLICK).render(95, DEADLINE)));
        assertEquals(Outcome.PASS, eval(real(single(SimonAction.PUNCH_AIR)),
                script().event(OPEN + 5, InputLog.Input.PUNCH).render(95, DEADLINE)));
    }

    @ParameterizedTest
    @EnumSource(value = SimonAction.class, names = {"MOVE_FORWARD", "MOVE_BACKWARD", "MOVE_LEFT", "MOVE_RIGHT"})
    void directionalMovementIsRelativeToStartingFacing(SimonAction action) {
        SimonChallenge c = real(single(action));
        InputLog perfect = SimonTestKit.perfect(c, OPEN, DEADLINE, false, false);
        assertEquals(Outcome.PASS, eval(c, perfect));
        SimonChallenge opposite = real(single(switch (action) {
            case MOVE_FORWARD -> SimonAction.MOVE_BACKWARD;
            case MOVE_BACKWARD -> SimonAction.MOVE_FORWARD;
            case MOVE_LEFT -> SimonAction.MOVE_RIGHT;
            default -> SimonAction.MOVE_LEFT;
        }));
        assertEquals(Outcome.FAIL, eval(opposite, perfect));
    }

    @Test
    void sequencesMustHappenInOrder() {
        SimonChallenge c = real(new Requirement.Sequence(List.of(Step.of(SimonAction.JUMP), Step.of(SimonAction.SNEAK))));
        assertEquals(Outcome.PASS, eval(c, script().event(110, InputLog.Input.JUMP).event(120, InputLog.Input.SNEAK_PRESS)
                .render(95, DEADLINE)));
        assertEquals(Outcome.FAIL, eval(c, script().event(120, InputLog.Input.JUMP).event(110, InputLog.Input.SNEAK_PRESS)
                .render(95, DEADLINE)), "wrong order");
        assertEquals(Outcome.FAIL, eval(c, script().event(110, InputLog.Input.JUMP).render(95, DEADLINE)), "incomplete");
    }

    @Test
    void conjunctionsNeedEveryPart() {
        SimonChallenge c = real(new Requirement.All(List.of(Step.of(SimonAction.LOOK_UP), Step.of(SimonAction.JUMP))));
        assertEquals(Outcome.FAIL, eval(c, script().event(110, InputLog.Input.JUMP).render(95, DEADLINE)));
        assertEquals(Outcome.PASS, eval(c, script().event(110, InputLog.Input.JUMP).at(115, b -> b.pitch = -75)
                .render(95, DEADLINE)));
        SimonChallenge fake = decoy(new Requirement.All(List.of(Step.of(SimonAction.LOOK_UP), Step.of(SimonAction.JUMP))));
        assertEquals(Outcome.FAIL, eval(fake, script().event(110, InputLog.Input.JUMP).render(95, DEADLINE)),
                "obeying any part of a decoy fails it");
    }

    @Test
    void sneakUntilTheBell() {
        SimonChallenge c = real(new Requirement.SneakUntilBell(40));
        assertEquals(Outcome.PASS, eval(c, script().at(OPEN + 2, b -> b.sneaking = true).at(OPEN + 45, b -> b.sneaking = false)
                .render(95, DEADLINE)));
        assertEquals(Outcome.FAIL, eval(c, script().at(OPEN + 2, b -> b.sneaking = true).at(OPEN + 20, b -> b.sneaking = false)
                .render(95, DEADLINE)), "released before the bell");
    }

    @Test
    void doNotMoveUntilGreen() {
        SimonChallenge c = real(new Requirement.StillUntilCue(30));
        assertEquals(Outcome.PASS, eval(c, script().at(OPEN + 35, b -> b.x += 4).render(95, DEADLINE)), "moving after green is fine");
        assertEquals(Outcome.FAIL, eval(c, script().at(OPEN + 20, b -> b.x += 4).render(95, DEADLINE)));
    }

    @Test
    void moveOnlyWhileTheSoundPlays() {
        SimonChallenge c = real(new Requirement.MoveWhileTone(4, 30));
        assertEquals(Outcome.PASS, eval(c, script().at(OPEN + 10, b -> b.x += 2).render(95, DEADLINE)));
        assertEquals(Outcome.FAIL, eval(c, script().render(95, DEADLINE)), "never moved");
        assertEquals(Outcome.FAIL, eval(c, script().at(OPEN + 10, b -> b.x += 2).at(OPEN + 50, b -> b.x += 2)
                .render(95, DEADLINE)), "kept moving after the sound stopped");
    }

    @Test
    void moveThenFreeze() {
        SimonChallenge c = real(new Requirement.MoveThenFreeze(20));
        assertEquals(Outcome.PASS, eval(c, script().at(OPEN + 5, b -> b.x += 2).render(95, DEADLINE)));
        assertEquals(Outcome.FAIL, eval(c, script().at(DEADLINE - 5, b -> b.x += 2).render(95, DEADLINE)));
    }

    @Test
    void rememberAndRecall() {
        SimonChallenge remember = new SimonChallenge(true, SimonChallenge.SIMON_PREFIX, "REMEMBER RED",
                List.of("simon_says", "remember", "red"), new Requirement.Remember(), 30, 3, "r", ColorZone.RED, 0, null, 0);
        assertEquals(Outcome.PASS, eval(remember, script().render(95, DEADLINE)));
        SimonChallenge recall = new SimonChallenge(true, SimonChallenge.SIMON_PREFIX, "GO TO THE COLOR I TOLD YOU TO REMEMBER",
                List.of("simon_says", "remember"), new Requirement.Single(Step.of(SimonAction.RECALL_COLOR)), 80, 3, "rc",
                null, 0, ColorZone.RED, 0);
        assertEquals(Outcome.PASS, eval(recall, script().at(OPEN + 10, b -> {
            b.x = 7.5;
            b.z = 7.5;
        }).render(95, DEADLINE)));
        assertEquals(Outcome.FAIL, eval(recall, script().at(OPEN + 10, b -> {
            b.x = -7.5;
            b.z = -7.5;
        }).render(95, DEADLINE)));
    }

    @Test
    void lookAtSimon() {
        SimonChallenge c = real(single(SimonAction.LOOK_AT_SIMON));
        assertEquals(Outcome.PASS, eval(c, SimonTestKit.perfect(c, OPEN, DEADLINE, false, false)));
        assertEquals(Outcome.FAIL, eval(c, script().render(95, DEADLINE)));
    }
}
