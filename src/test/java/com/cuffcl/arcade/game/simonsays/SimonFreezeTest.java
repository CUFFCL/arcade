package com.cuffcl.arcade.game.simonsays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.game.games.simonsays.SimonTuning;
import com.cuffcl.arcade.game.games.simonsays.challenge.ChallengeEvaluator;
import com.cuffcl.arcade.game.games.simonsays.challenge.ChallengeEvaluator.Outcome;
import com.cuffcl.arcade.game.games.simonsays.challenge.InputLog;
import com.cuffcl.arcade.game.games.simonsays.challenge.Requirement;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonAction;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonChallenge;
import com.cuffcl.arcade.game.games.simonsays.challenge.Step;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Real playtest: Simon said FREEZE, the player stopped, and was still eliminated. Movement here
 * follows vanilla ground physics: walking 0.216 and sprinting 0.281 blocks per tick, and once the
 * keys are released the speed drops by the ground friction (x0.546) every tick, so a player keeps
 * sliding about 1.2 times their speed after they let go.
 */
class SimonFreezeTest {

    private static final long OPEN = 100;
    private static final long DEADLINE = 160;
    private static final double WALK = 0.2158;
    private static final double SPRINT = 0.2806;
    private static final double FRICTION = 0.546;
    private final SimonTestKit.FakeArena arena = new SimonTestKit.FakeArena();

    /** The grace the game uses: still-grace-ticks plus one tick of ping compensation (50 ms). */
    private static int grace() {
        return SimonTuning.defaults().stillGraceTicks() + 1;
    }

    private static SimonChallenge freeze() {
        return new SimonChallenge(true, SimonChallenge.SIMON_PREFIX, "FREEZE", List.of("simon_says", "freeze"),
                new Requirement.Single(Step.of(SimonAction.FREEZE)), 60, 1, "freeze", null, 0, null, 0);
    }

    /**
     * A player moving at {@code speed} who lets go of the keys {@code reaction} ticks after the
     * command became readable; {@code keepWalking} ticks of deliberate movement continue afterwards
     * at {@code walkOn} blocks per tick.
     */
    private static InputLog player(double speed, int reaction, double walkOn) {
        InputLog log = new InputLog();
        double x = 0;
        double v = speed;
        for (long t = OPEN - 20; t <= DEADLINE; t++) {
            log.sample(new InputLog.Sample(t, x, 64, 0, 90f, 10f, false, speed > WALK, 0));
            if (t >= OPEN + reaction) {
                v = walkOn > 0 ? walkOn : v * FRICTION;
            }
            x += v;
        }
        return log;
    }

    private Outcome eval(InputLog log) {
        return ChallengeEvaluator.evaluate(freeze(), log, OPEN, DEADLINE, grace(), arena);
    }

    @Test
    void aPlayerWhoStopsWithANormalReactionTimePasses() {
        // 300 to 600 ms to read FREEZE and let go, from a walk or a sprint
        for (int reaction = 6; reaction <= 12; reaction++) {
            assertEquals(Outcome.PASS, eval(player(WALK, reaction, 0)), "walking, stopped after " + reaction + " ticks");
            assertEquals(Outcome.PASS, eval(player(SPRINT, reaction, 0)), "sprinting, stopped after " + reaction + " ticks");
        }
    }

    @Test
    void standingStillAndTurningTheHeadPasses() {
        InputLog log = new InputLog();
        for (long t = OPEN - 5; t <= DEADLINE; t++) {
            log.sample(new InputLog.Sample(t, 0, 64, 0, (t * 37) % 360, (t * 13) % 90 - 45, false, false, 0));
        }
        assertEquals(Outcome.PASS, eval(log), "head rotation is not movement");
    }

    @Test
    void walkingOnFails() {
        assertEquals(Outcome.FAIL, eval(player(WALK, 30, 0)), "still walking a second after the command");
        assertEquals(Outcome.FAIL, eval(player(SPRINT, 25, 0)), "still sprinting");
    }

    @Test
    void creepingSlowlyStillFails() {
        // sneak-walking (0.065 b/t) through the whole window: about 3 blocks, never stopped
        assertEquals(Outcome.FAIL, eval(player(0.065, 0, 0.065)));
        // stopping, then stepping off half a block later on
        InputLog log = player(WALK, 8, 0);
        InputLog stepped = new InputLog();
        for (InputLog.Sample s : log.samples()) {
            double extra = s.tick() >= OPEN + 40 ? 0.6 : 0;
            stepped.sample(new InputLog.Sample(s.tick(), s.x() + extra, s.y(), s.z(), s.yaw(), s.pitch(), false, false, 0));
        }
        assertEquals(Outcome.FAIL, eval(stepped), "a deliberate step after stopping");
    }

    @Test
    void jumpingDuringTheFreezeFails() {
        InputLog log = player(0, 0, 0);
        log.record(InputLog.Input.JUMP, OPEN + 30);
        assertEquals(Outcome.FAIL, eval(log));
    }

    @Test
    void landingFromAJumpStartedBeforeTheCommandIsNotMovement() {
        // jumped forward while sprinting just before FREEZE appeared, keys released on reading it
        InputLog log = new InputLog();
        double x = 0;
        double y = 64;
        double vx = SPRINT * 1.3;
        double vy = 0.42;
        for (long t = OPEN - 4; t <= DEADLINE; t++) {
            log.sample(new InputLog.Sample(t, x, y, 0, 90f, 0f, false, true, 0));
            boolean airborne = y > 64 || vy > 0;
            x += vx;
            if (airborne) {
                y += vy;
                vy = (vy - 0.08) * 0.98;
                if (y <= 64) {
                    y = 64;
                    vy = 0;
                }
                vx *= t >= OPEN + 8 ? 0.91 : 1.0;
            } else {
                vx *= FRICTION;
            }
        }
        log.record(InputLog.Input.JUMP, OPEN - 4);
        assertEquals(Outcome.PASS, eval(log));
    }

    @Test
    void theCheckReportsWhatItMeasured() {
        ChallengeEvaluator.StillCheck check = ChallengeEvaluator.stillCheck(player(SPRINT, grace(), 0), OPEN + grace(), DEADLINE);
        assertTrue(check.ok(), check.toString());
        // measured after the reaction grace AND the settle ticks: a sprint released at the end of the grace
        // has slid out by then, so momentum never counts, and the drift measured is (almost) nothing
        assertTrue(check.residualSpeed() < 0.05, "the slide is over when the measurement begins: " + check);
        assertTrue(check.anchorTick() >= OPEN + grace() + ChallengeEvaluator.SETTLE_TICKS, "after the settle: " + check);
        assertTrue(check.drift() < 0.1, "nothing left to measure from the old momentum: " + check);
        assertTrue(check.allowed() < 0.9, "and never anything like a walk: " + check);
    }

    /**
     * Packet jitter: the server gets the movement bunched (nothing for a tick, then two ticks at once).
     * A sample right after a gap reads as "no speed", which used to shrink the slide allowance and fail a
     * player who stopped correctly. Measured after the settle, the stop passes however it was delivered.
     */
    @Test
    void jitteredPacketsNeverFailAPlayerWhoStopped() {
        for (int reaction = 2; reaction <= grace(); reaction++) {
            for (double speed : new double[] {WALK, SPRINT, 0.33}) {
                InputLog log = new InputLog();
                double x = 0;
                double v = speed;
                double shown = 0;
                for (long t = OPEN - 20; t <= DEADLINE; t++) {
                    if (t >= OPEN + reaction) {
                        v *= FRICTION;
                    }
                    x += v;
                    // every third tick the packet is late: the server keeps the old position, then catches up
                    if ((t % 3) != 0) {
                        shown = x;
                    }
                    log.sample(new InputLog.Sample(t, shown, 64, 0, 90f + (t % 7) * 9f, 10f, false, false, 0));
                }
                assertEquals(Outcome.PASS, ChallengeEvaluator.evaluate(freeze(), log, OPEN, DEADLINE, grace(), arena),
                        "stopped " + reaction + " ticks in at " + speed + " b/t, with jitter and head turning");
            }
        }
    }

    @Test
    void walkingOnAfterTheSettleStillFails() {
        assertEquals(Outcome.FAIL, ChallengeEvaluator.evaluate(freeze(), player(WALK, grace() + 8, 0.12), OPEN, DEADLINE,
                grace(), arena), "slow walking after the reaction time is not freezing");
    }

    /**
     * Paper, 200 ms: a player sprint-jumping lets go of the keys at a normal reaction time while in the air,
     * lands well after the grace and slides on; with jittered packets the speed at the landing read 0 and the
     * slide failed them (moved 0.47, allowed 0.35). The settle now starts at the landing.
     */
    @Test
    void aSprintJumpReleasedInTheAirLandsAndSlidesWithoutFailing() {
        for (int release = 4; release <= grace(); release++) {
            InputLog log = new InputLog();
            double x = 0;
            double y = 64;
            double vx = 0.33;
            double vy = 0;
            boolean air = false;
            double shown = 0;
            double shownY = 64;
            for (long t = OPEN - 20; t <= DEADLINE; t++) {
                boolean keys = t < OPEN + release;
                if (!air && keys && (t % 12 == 0 || t == OPEN + release - 3)) {
                    vy = 0.42;
                    air = true;
                }
                if (air) {
                    y += vy;
                    vy = (vy - 0.08) * 0.98;
                    vx *= 0.91;
                    if (y <= 64) {
                        y = 64;
                        air = false;
                    }
                } else {
                    vx = keys ? 0.33 : vx * FRICTION;
                }
                x += vx;
                if (t % 3 != 0) {
                    shown = x;
                    shownY = y;
                }
                log.sample(new InputLog.Sample(t, shown, shownY, 0, 90f, 10f, false, keys, 0));
            }
            assertEquals(Outcome.PASS, ChallengeEvaluator.evaluate(freeze(), log, OPEN, DEADLINE, grace(), arena),
                    "released in the air " + release + " ticks in");
        }
    }
}
