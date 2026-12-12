package com.cuffcl.arcade.game.simonsays;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.cuffcl.arcade.game.games.simonsays.challenge.ChallengeEvaluator;
import com.cuffcl.arcade.game.games.simonsays.challenge.ChallengeEvaluator.Outcome;
import com.cuffcl.arcade.game.games.simonsays.challenge.InputLog;
import com.cuffcl.arcade.game.games.simonsays.challenge.Requirement;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonAction;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonChallenge;
import com.cuffcl.arcade.game.games.simonsays.challenge.Step;
import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

/**
 * Simon's difficulty must come from the commands, not from detection that fails a player who did
 * what was asked. Each case here was a way to obey a real command and still get a strike.
 */
class SimonFairDetectionTest {

    private static final long TYPED = 80;   // the command's words start to appear and be spoken
    private static final long OPEN = 100;   // fully typed: the window opens
    private static final long DEADLINE = 160;
    private static final int GRACE = 13;
    private final SimonTestKit.FakeArena arena = new SimonTestKit.FakeArena();

    private static SimonChallenge real(SimonAction a) {
        return new SimonChallenge(true, SimonChallenge.SIMON_PREFIX, a.text(), List.of("simon_says"),
                new Requirement.Single(Step.of(a)), 60, 1, "x", null, 0, null, 0);
    }

    private static SimonChallenge decoy(SimonAction a) {
        return new SimonChallenge(false, "SIMON SAID", a.text(), List.of("simon_said"),
                new Requirement.Single(Step.of(a)), 60, 1, "x", null, 0, null, 0);
    }

    /** One sample per tick from the typing on; {@code body} may change the pose per tick. */
    private static InputLog log(boolean sneaking, Consumer<float[]> pose) {
        InputLog log = new InputLog();
        for (long t = TYPED; t <= DEADLINE; t++) {
            float[] yawPitch = {0f, 0f, t};
            pose.accept(yawPitch);
            log.sample(new InputLog.Sample(t, 0, 64, 0, yawPitch[0], yawPitch[1], sneaking, false, 0));
        }
        return log;
    }

    private Outcome eval(SimonChallenge c, InputLog log) {
        return ChallengeEvaluator.evaluate(c, log, TYPED, OPEN, DEADLINE, GRACE, arena);
    }

    @Test
    void jumpingAsTheWordAppearsCounts() {
        InputLog log = log(false, p -> { });
        log.record(InputLog.Input.JUMP, OPEN - 6);
        assertEquals(Outcome.PASS, eval(real(SimonAction.JUMP), log), "reacting to the spoken and appearing word");
        assertEquals(Outcome.FAIL, eval(real(SimonAction.JUMP), log(false, p -> { })), "not jumping at all");
        // a decoy is still judged leniently: a jump while it was typed is not obeying it
        assertEquals(Outcome.PASS, eval(decoy(SimonAction.JUMP), log));
    }

    @Test
    void turningAroundWhileTheCommandAppearsCounts() {
        InputLog log = log(false, p -> p[0] = p[2] >= OPEN - 4 ? 180f : 0f);
        assertEquals(Outcome.PASS, eval(real(SimonAction.TURN_AROUND), log));
    }

    @Test
    void alreadySneakingIsSneaking() {
        assertEquals(Outcome.PASS, eval(real(SimonAction.SNEAK), log(true, p -> { })));
        assertEquals(Outcome.FAIL, eval(real(SimonAction.SNEAK), log(false, p -> { })));
        assertEquals(Outcome.PASS, eval(decoy(SimonAction.SNEAK), log(true, p -> { })), "holding sneak is not obeying a decoy");
    }

    @Test
    void lookingUpThenBackDownToReadTheScreenCounts() {
        InputLog lookedUp = log(false, p -> p[1] = p[2] >= OPEN + 5 && p[2] < OPEN + 20 ? -70f : 10f);
        assertEquals(Outcome.PASS, eval(real(SimonAction.LOOK_UP), lookedUp));
        InputLog glance = log(false, p -> p[1] = p[2] == OPEN + 5 ? -70f : 10f);
        assertEquals(Outcome.FAIL, eval(real(SimonAction.LOOK_UP), glance), "a one-tick flick is not looking up");
    }
}
