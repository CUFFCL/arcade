package com.cuffcl.arcade.game.simonsays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.game.ColorZone;
import com.cuffcl.arcade.game.games.simonsays.challenge.Capability;
import com.cuffcl.arcade.game.games.simonsays.challenge.ChallengeEvaluator;
import com.cuffcl.arcade.game.games.simonsays.challenge.ChallengeValidator;
import com.cuffcl.arcade.game.games.simonsays.challenge.GenContext;
import com.cuffcl.arcade.game.games.simonsays.challenge.InputLog;
import com.cuffcl.arcade.game.games.simonsays.challenge.Requirement;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonAction;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonChallenge;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonChallengeGenerator;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonPhase;
import com.cuffcl.arcade.game.games.simonsays.challenge.Step;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Property based fuzzing of the Simon command engine. For tens of thousands of generated
 * commands across every phase, capability combination and seed, it verifies that each command is
 * valid, has a finite deadline, follows the prefix rule, is possible (a perfect player passes),
 * is detectable (an idle player fails real active commands) and that ignoring decoys always passes.
 */
class SimonFuzzTest {

    private static final long OPEN = 1000;
    private static final int GRACE = 8;
    private static final List<Set<Capability>> CAPABILITY_SETS = List.of(
            EnumSet.of(Capability.SIMON_TARGET),
            EnumSet.of(Capability.SIMON_TARGET, Capability.COLOR_ZONES),
            EnumSet.of(Capability.SIMON_TARGET, Capability.MARKERS, Capability.CIRCLE),
            EnumSet.allOf(Capability.class));

    @Test
    void thousandsOfGeneratedCommandsSatisfyEveryInvariant() {
        SimonTestKit.FakeArena arena = new SimonTestKit.FakeArena();
        int checked = 0;
        int realActive = 0;
        int decoysThatCanFail = 0;
        List<String> failures = new ArrayList<>();
        Random flags = new Random(7);
        for (long seed = 0; seed < 150; seed++) {
            for (Set<Capability> caps : CAPABILITY_SETS) {
                SimonChallengeGenerator generator = new SimonChallengeGenerator(seed * 31 + caps.size());
                ColorZone rememberedColor = null;
                int rememberedSlot = 0;
                for (SimonPhase phase : SimonPhase.values()) {
                    for (int i = 0; i < 15; i++) {
                        boolean sneaking = flags.nextInt(4) == 0;
                        boolean sprinting = flags.nextInt(6) == 0;
                        List<ColorZone> colors = caps.contains(Capability.COLOR_ZONES)
                                ? List.of(ColorZone.RED, ColorZone.BLUE, ColorZone.GREEN, ColorZone.YELLOW) : List.of();
                        GenContext ctx = new GenContext(phase, caps, colors, rememberedColor, rememberedSlot, sneaking,
                                sprinting, 60, 2 + flags.nextInt(40));
                        SimonChallenge c = generator.next(ctx);
                        checked++;
                        String id = "seed=" + seed + " caps=" + caps + " phase=" + phase + " cmd='" + c.fullText() + "'";

                        List<String> problems = ChallengeValidator.validate(c, ctx);
                        if (!problems.isEmpty()) {
                            failures.add(id + " invalid: " + problems);
                            continue;
                        }
                        if (c.responseTicks() <= 0 || c.responseTicks() > ChallengeValidator.MAX_RESPONSE_TICKS) {
                            failures.add(id + " deadline not finite");
                        }
                        if (c.real() != c.fullText().startsWith(SimonChallenge.SIMON_PREFIX + " ")) {
                            failures.add(id + " prefix rule broken");
                        }
                        long deadline = OPEN + c.responseTicks();
                        InputLog idle = SimonTestKit.idle(OPEN, deadline, sneaking, sprinting);
                        InputLog perfect = SimonTestKit.perfect(c, OPEN, deadline, sneaking, sprinting);
                        if (c.real()) {
                            if (ChallengeEvaluator.evaluate(c, perfect, OPEN, deadline, GRACE, arena) != ChallengeEvaluator.Outcome.PASS) {
                                failures.add(id + " impossible: a perfect player fails");
                            }
                            if (requiresActivity(c, sneaking)) {
                                realActive++;
                                if (ChallengeEvaluator.evaluate(c, idle, OPEN, deadline, GRACE, arena) != ChallengeEvaluator.Outcome.FAIL) {
                                    failures.add(id + " undetectable: doing nothing passes an active command");
                                }
                            }
                        } else {
                            if (ChallengeEvaluator.evaluate(c, idle, OPEN, deadline, GRACE, arena) != ChallengeEvaluator.Outcome.PASS) {
                                failures.add(id + " ignoring a decoy failed");
                            }
                            if (c.decoyCanFail() && obeyingIsVisible(c)) {
                                decoysThatCanFail++;
                                if (ChallengeEvaluator.evaluate(c, perfect, OPEN, deadline, GRACE, arena) != ChallengeEvaluator.Outcome.FAIL) {
                                    failures.add(id + " obeying a decoy was not detected");
                                }
                            }
                        }
                        if (c.requirement() instanceof Requirement.Remember) {
                            rememberedColor = c.rememberColor();
                            rememberedSlot = c.rememberSlot();
                        } else if (c.recallColor() != null) {
                            rememberedColor = null;
                        } else if (c.recallSlot() > 0) {
                            rememberedSlot = 0;
                        }
                    }
                }
            }
        }
        assertTrue(failures.isEmpty(), failures.size() + " violations, first: " + failures.subList(0, Math.min(10, failures.size())));
        assertEquals(150 * CAPABILITY_SETS.size() * SimonPhase.values().length * 15, checked);
        assertTrue(realActive > 5000, "plenty of real commands checked: " + realActive);
        assertTrue(decoysThatCanFail > 1000, "plenty of decoys checked: " + decoysThatCanFail);
    }

    /** Whether a real command needs the player to do something (as opposed to standing still or nothing). */
    private static boolean requiresActivity(SimonChallenge c, boolean sneakingAtStart) {
        return switch (c.requirement()) {
            case Requirement.Single s -> active(s.step(), c);
            case Requirement.All a -> a.steps().stream().anyMatch(st -> active(st, c));
            case Requirement.Sequence q -> true;
            case Requirement.SneakUntilBell b -> !sneakingAtStart;
            case Requirement.MoveWhileTone m -> true;
            case Requirement.MoveThenFreeze f -> true;
            case Requirement.StillUntilCue cue -> false;
            case Requirement.Remember r -> false;
        };
    }

    private static boolean active(Step step, SimonChallenge c) {
        SimonAction a = step.action();
        if (a.kind() == SimonAction.Kind.STILL) {
            return false;
        }
        if (a == SimonAction.SELECT_SLOT && step.slot() == 1 || a == SimonAction.RECALL_SLOT && c.recallSlot() == 1) {
            return false;
        }
        // These already hold at the test start position, so doing nothing legitimately passes.
        return switch (a) {
            case STAY_OFF, LEAVE_MARKER, ENTER_CIRCLE, INSIDE_RING, STOP_SNEAKING, STOP_SPRINTING, LOOK_AWAY_SIMON -> false;
            default -> true;
        };
    }

    /** Whether performing the decoy changes something a server can observe from the start position. */
    private static boolean obeyingIsVisible(SimonChallenge c) {
        return switch (c.requirement()) {
            case Requirement.Single s -> active(s.step(), c) && s.step().action().fakeable();
            case Requirement.All a -> a.steps().stream().anyMatch(st -> active(st, c) && st.action().fakeable());
            case Requirement.Sequence q -> q.steps().stream().anyMatch(st -> active(st, c) && st.action().fakeable());
            case Requirement.SneakUntilBell b -> true;
            case Requirement.MoveWhileTone m -> true;
            case Requirement.MoveThenFreeze f -> true;
            default -> false;
        };
    }

    @Test
    void generatorNeverReturnsInvalidCommandsEvenUnderPressure() {
        SimonChallengeGenerator g = new SimonChallengeGenerator(123);
        GenContext minimal = new GenContext(SimonPhase.FINAL, EnumSet.noneOf(Capability.class), List.of(), null, 0, false,
                false, 160, 2);
        for (int i = 0; i < 5000; i++) {
            SimonChallenge c = g.next(minimal);
            assertTrue(ChallengeValidator.validate(c, minimal).isEmpty(), c.fullText());
        }
    }
}
