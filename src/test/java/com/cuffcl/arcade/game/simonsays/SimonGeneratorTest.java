package com.cuffcl.arcade.game.simonsays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.game.ColorZone;
import com.cuffcl.arcade.game.games.simonsays.SimonStrikes;
import com.cuffcl.arcade.game.games.simonsays.SimonTuning;
import com.cuffcl.arcade.game.games.simonsays.challenge.Capability;
import com.cuffcl.arcade.game.games.simonsays.challenge.ChallengeValidator;
import com.cuffcl.arcade.game.games.simonsays.challenge.GenContext;
import com.cuffcl.arcade.game.games.simonsays.challenge.Requirement;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonAction;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonChallenge;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonChallengeGenerator;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonPhase;
import com.cuffcl.arcade.game.games.simonsays.challenge.Step;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SimonGeneratorTest {

    static GenContext ctx(SimonPhase phase, Set<Capability> caps) {
        List<ColorZone> colors = caps.contains(Capability.COLOR_ZONES)
                ? List.of(ColorZone.RED, ColorZone.BLUE, ColorZone.GREEN, ColorZone.YELLOW) : List.of();
        return new GenContext(phase, caps, colors, null, 0, false, false, 60, 12);
    }

    private static List<SimonChallenge> run(long seed, GenContext ctx, int n) {
        SimonChallengeGenerator g = new SimonChallengeGenerator(seed);
        List<SimonChallenge> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            out.add(g.next(ctx));
        }
        return out;
    }

    @Test
    void sameSeedSameCommands() {
        GenContext c = ctx(SimonPhase.THREE, EnumSet.allOf(Capability.class));
        List<String> a = run(99, c, 50).stream().map(SimonChallenge::fullText).toList();
        List<String> b = run(99, c, 50).stream().map(SimonChallenge::fullText).toList();
        assertEquals(a, b);
        assertNotEquals(a, run(100, c, 50).stream().map(SimonChallenge::fullText).toList());
    }

    @Test
    void phaseOneIsSimpleAndMostlyReal() {
        List<SimonChallenge> list = run(1, ctx(SimonPhase.ONE, EnumSet.allOf(Capability.class)), 400);
        long real = list.stream().filter(SimonChallenge::real).count();
        assertTrue(real > 280, "phase 1 is mostly real commands: " + real);
        for (SimonChallenge c : list) {
            assertFalse(c.requirement() instanceof Requirement.Sequence, "no sequences in phase 1");
            assertFalse(c.requirement() instanceof Requirement.All, "no compound commands in phase 1");
            assertTrue(c.responseTicks() >= 60, "phase 1 gives at least 3 seconds");
        }
    }

    @Test
    void laterPhasesAreFasterAndTrickier() {
        List<SimonChallenge> one = run(2, ctx(SimonPhase.ONE, EnumSet.allOf(Capability.class)), 300);
        List<SimonChallenge> four = run(2, ctx(SimonPhase.FOUR, EnumSet.allOf(Capability.class)), 300);
        double avgOne = one.stream().mapToInt(SimonChallenge::responseTicks).average().orElse(0);
        double avgFour = four.stream().mapToInt(SimonChallenge::responseTicks).average().orElse(0);
        assertTrue(avgFour < avgOne);
        assertTrue(four.stream().anyMatch(c -> c.requirement() instanceof Requirement.All));
        assertTrue(four.stream().anyMatch(c -> c.requirement() instanceof Requirement.Sequence));
        assertTrue(four.stream().anyMatch(c -> !c.real() && c.prefix().startsWith("SIMON")),
                "believable decoys like SIMON SAID appear later");
        assertTrue(four.stream().filter(SimonChallenge::real).count() < one.stream().filter(SimonChallenge::real).count());
    }

    @Test
    void lateNearMissDecoysAreNeverAcceptedAsReal() {
        List<SimonChallenge> four = run(9, ctx(SimonPhase.FOUR, EnumSet.allOf(Capability.class)), 600);
        List<SimonChallenge> nearMiss = four.stream()
                .filter(c -> c.prefix().equals("SIMON SAY") || c.prefix().equals("SAYS SIMON")).toList();
        assertFalse(nearMiss.isEmpty(), "phase 4 uses near misses of the real prefix");
        for (SimonChallenge c : nearMiss) {
            assertFalse(c.real(), c.fullText());
            // spoken as written ("Simon say ..."), never as the real prefix
            assertTrue(c.voiceTokens().get(0).startsWith("prefix_") && !c.voiceTokens().contains("prefix_simon_says"),
                    c.fullText());
        }
        // EASY fakes never use Simon's name; the close wording starts at NORMAL
        List<SimonChallenge> one = run(9, ctx(SimonPhase.ONE, EnumSet.allOf(Capability.class)), 600);
        assertTrue(one.stream().filter(c -> !c.real()).noneMatch(c -> c.prefix().contains("SIMON")),
                "EASY fakes are obvious");
    }

    @Test
    void neverRepeatsRecentPatterns() {
        SimonChallengeGenerator g = new SimonChallengeGenerator(3);
        GenContext c = ctx(SimonPhase.TWO, EnumSet.allOf(Capability.class));
        List<String> history = new ArrayList<>();
        for (int i = 0; i < 300; i++) {
            SimonChallenge next = g.next(c);
            int from = Math.max(0, history.size() - 6);
            assertFalse(history.subList(from, history.size()).contains(next.signature()), "repeat at " + i);
            history.add(next.signature());
        }
    }

    @Test
    void manyDistinctCommands() {
        Set<String> distinct = new HashSet<>();
        for (SimonPhase phase : SimonPhase.values()) {
            for (long seed = 0; seed < 40; seed++) {
                for (SimonChallenge c : run(seed, ctx(phase, EnumSet.allOf(Capability.class)), 30)) {
                    distinct.add(c.fullText());
                }
            }
        }
        assertTrue(distinct.size() > 400, "thousands of combinations should yield hundreds of distinct texts: " + distinct.size());
    }

    @Test
    void capabilitiesAreRespected() {
        for (SimonChallenge c : run(4, ctx(SimonPhase.FOUR, EnumSet.noneOf(Capability.class)), 600)) {
            String text = c.command();
            assertFalse(text.contains("RED") || text.contains("BLUE") || text.contains("GREEN") && !text.contains("UNTIL GREEN"),
                    "no colour zone commands without zones: " + text);
            assertFalse(text.contains("CIRCLE") || text.contains("RING"), text);
            assertFalse(text.contains("SIMON"), text);
            assertFalse(text.contains("MARKED"), text);
        }
    }

    @Test
    void memoryIsSetBeforeRecallAndRecallMatchesIt() {
        SimonChallengeGenerator g = new SimonChallengeGenerator(5);
        ColorZone remembered = null;
        int rememberedSlot = 0;
        int recalls = 0;
        for (int i = 0; i < 800; i++) {
            GenContext c = new GenContext(SimonPhase.THREE, EnumSet.allOf(Capability.class),
                    List.of(ColorZone.RED, ColorZone.BLUE, ColorZone.GREEN, ColorZone.YELLOW), remembered, rememberedSlot,
                    false, false, 60, 10);
            SimonChallenge next = g.next(c);
            assertTrue(ChallengeValidator.validate(next, c).isEmpty());
            if (next.requirement() instanceof Requirement.Remember) {
                assertTrue(next.real(), "memory instructions are always real");
                remembered = next.rememberColor();
                rememberedSlot = next.rememberSlot();
            } else if (next.recallColor() != null || next.recallSlot() > 0) {
                recalls++;
                if (next.recallColor() != null) {
                    assertEquals(remembered, next.recallColor());
                    remembered = null;
                } else {
                    assertEquals(rememberedSlot, next.recallSlot());
                    rememberedSlot = 0;
                }
            }
        }
        assertTrue(recalls > 5);
    }

    @Test
    void validatorRejectsInvalidChallenges() {
        GenContext c = ctx(SimonPhase.THREE, EnumSet.of(Capability.SIMON_TARGET));
        SimonChallenge fakeWithRealPrefix = new SimonChallenge(false, SimonChallenge.SIMON_PREFIX, "JUMP", List.of("jump"),
                new Requirement.Single(Step.of(SimonAction.JUMP)), 40, 1, "x", null, 0, null, 0);
        assertFalse(ChallengeValidator.validate(fakeWithRealPrefix, c).isEmpty());
        SimonChallenge contradiction = new SimonChallenge(true, SimonChallenge.SIMON_PREFIX, "LOOK UP AND LOOK DOWN",
                List.of("simon_says"), new Requirement.All(List.of(Step.of(SimonAction.LOOK_UP), Step.of(SimonAction.LOOK_DOWN))),
                40, 1, "x", null, 0, null, 0);
        assertFalse(ChallengeValidator.validate(contradiction, c).isEmpty());
        SimonChallenge stillAndJump = new SimonChallenge(true, SimonChallenge.SIMON_PREFIX, "STAND STILL AND JUMP",
                List.of("simon_says"), new Requirement.All(List.of(Step.of(SimonAction.STAND_STILL), Step.of(SimonAction.JUMP))),
                40, 1, "x", null, 0, null, 0);
        assertFalse(ChallengeValidator.validate(stillAndJump, c).isEmpty());
        SimonChallenge missingZones = new SimonChallenge(true, SimonChallenge.SIMON_PREFIX, "STAND ON RED",
                List.of("simon_says"), new Requirement.Single(Step.color(SimonAction.STAND_ON, ColorZone.RED)), 80, 1, "x",
                null, 0, null, 0);
        assertFalse(ChallengeValidator.validate(missingZones, c).isEmpty());
        SimonChallenge tooFast = new SimonChallenge(true, SimonChallenge.SIMON_PREFIX, "JUMP", List.of("simon_says"),
                new Requirement.Single(Step.of(SimonAction.JUMP)), 5, 1, "x", null, 0, null, 0);
        assertFalse(ChallengeValidator.validate(tooFast, c).isEmpty());
        SimonChallenge emptySequence = new SimonChallenge(true, SimonChallenge.SIMON_PREFIX, "JUMP", List.of("simon_says"),
                new Requirement.Sequence(List.of(Step.of(SimonAction.JUMP))), 40, 1, "x", null, 0, null, 0);
        assertFalse(ChallengeValidator.validate(emptySequence, c).isEmpty());
        SimonChallenge recallWithoutMemory = new SimonChallenge(true, SimonChallenge.SIMON_PREFIX, "SELECT THE SLOT",
                List.of("simon_says"), new Requirement.Single(Step.of(SimonAction.RECALL_SLOT)), 40, 1, "x", null, 0, null, 3);
        assertFalse(ChallengeValidator.validate(recallWithoutMemory, c).isEmpty());
        SimonChallenge stopSneakingOutOfContext = new SimonChallenge(true, SimonChallenge.SIMON_PREFIX, "STOP SNEAKING",
                List.of("simon_says"), new Requirement.Single(Step.of(SimonAction.STOP_SNEAKING)), 40, 1, "x", null, 0, null, 0);
        assertFalse(ChallengeValidator.validate(stopSneakingOutOfContext, c).isEmpty());
        SimonChallenge badBell = new SimonChallenge(true, SimonChallenge.SIMON_PREFIX, "SNEAK UNTIL THE BELL",
                List.of("simon_says"), new Requirement.SneakUntilBell(200), 40, 1, "x", null, 0, null, 0);
        assertFalse(ChallengeValidator.validate(badBell, c).isEmpty());
        SimonChallenge unknownVoice = new SimonChallenge(true, SimonChallenge.SIMON_PREFIX, "JUMP", List.of("dance"),
                new Requirement.Single(Step.of(SimonAction.JUMP)), 40, 1, "x", null, 0, null, 0);
        assertFalse(ChallengeValidator.validate(unknownVoice, c).isEmpty());
    }

    @Test
    void strikeRules() {
        SimonTuning t = SimonTuning.defaults();
        assertEquals(2, SimonStrikes.allowed(SimonPhase.ONE, t));
        assertEquals(2, SimonStrikes.allowed(SimonPhase.THREE, t));
        assertEquals(1, SimonStrikes.allowed(SimonPhase.FOUR, t));
        assertEquals(1, SimonStrikes.allowed(SimonPhase.FINAL, t), "final round is sudden death");
        assertFalse(SimonStrikes.eliminates(1, SimonPhase.ONE, t), "first strike is a warning");
        assertTrue(SimonStrikes.eliminates(2, SimonPhase.ONE, t));
        assertTrue(SimonStrikes.eliminates(1, SimonPhase.FINAL, t));
        assertTrue(SimonStrikes.mercy(5, 5, SimonPhase.TWO, t));
        assertFalse(SimonStrikes.mercy(4, 5, SimonPhase.TWO, t));
        assertFalse(SimonStrikes.mercy(5, 5, SimonPhase.FINAL, t));
        assertFalse(SimonStrikes.mercy(1, 1, SimonPhase.ONE, t));
    }

    @Test
    void phasesFollowElapsedTime() {
        assertEquals(SimonPhase.ONE, SimonPhase.forElapsed(10, false, 35, 80, 130));
        assertEquals(SimonPhase.TWO, SimonPhase.forElapsed(40, false, 35, 80, 130));
        assertEquals(SimonPhase.THREE, SimonPhase.forElapsed(90, false, 35, 80, 130));
        assertEquals(SimonPhase.FOUR, SimonPhase.forElapsed(140, false, 35, 80, 130));
        assertEquals(SimonPhase.FINAL, SimonPhase.forElapsed(10, true, 35, 80, 130));
        assertTrue(SimonPhase.FOUR.baseResponseTicks() >= 30 && SimonPhase.FOUR.baseResponseTicks() <= 40,
                "phase 4 is about 1.5-2 seconds");
    }
}
