package com.cuffcl.arcade.game.simonsays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.game.games.simonsays.SimonQa;
import com.cuffcl.arcade.game.games.simonsays.challenge.Capability;
import com.cuffcl.arcade.game.games.simonsays.challenge.GenContext;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonChallenge;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonChallengeGenerator;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonPhase;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Simon Says QA scripts find the requested command types and describe them for the QA admin. */
class SimonQaTest {

    private static SimonChallenge find(SimonQa.Script script, int index, GenContext ctx, long seed) {
        SimonChallengeGenerator gen = new SimonChallengeGenerator(seed);
        SimonChallenge c = gen.next(ctx);
        for (int i = 0; i < 400 && !script.filter(index).test(c); i++) {
            c = gen.next(ctx);
        }
        return c;
    }

    @Test
    void everyScriptFindsItsCommandType() {
        for (String mode : List.of("basic", "fake", "fast", "compound", "color")) {
            SimonQa.Script script = SimonQa.script(mode);
            GenContext ctx = SimonGeneratorTest.ctx(script.phaseFor(0), EnumSet.allOf(Capability.class));
            SimonChallenge c = find(script, 0, ctx, mode.hashCode());
            assertTrue(script.filter(0).test(c), mode + " -> " + c.fullText());
        }
        SimonQa.Script memory = SimonQa.script("memory");
        SimonChallenge remember = find(memory, 0, SimonGeneratorTest.ctx(SimonPhase.THREE,
                EnumSet.allOf(Capability.class)), 3);
        assertEquals("MEMORY", SimonQa.type(remember), remember.fullText());
    }

    @Test
    void scriptsHaveTheAdvertisedShape() {
        assertEquals(20, SimonQa.script("random").commands());
        assertEquals(SimonPhase.ONE, SimonQa.script("random").phaseFor(0));
        assertEquals(SimonPhase.FOUR, SimonQa.script("random").phaseFor(19));
        assertEquals(SimonPhase.THREE, SimonQa.script("difficulty-3").phaseFor(5));
        assertTrue(SimonQa.script("final").finalRound());
        assertTrue(SimonQa.script("wrong").wrongOnly());
        assertEquals(0, SimonQa.script("wrong").commands());
    }

    @Test
    void debugLinesNameIdTypeExpectationDeadlineAndRealness() {
        GenContext ctx = SimonGeneratorTest.ctx(SimonPhase.FOUR, EnumSet.allOf(Capability.class));
        SimonChallenge c = find(SimonQa.script("compound"), 0, ctx, 14);
        List<String> lines = SimonQa.describe(14, SimonPhase.FOUR, c, 17);
        assertTrue(lines.get(0).startsWith("Challenge #14 • Difficulty 4"), lines.get(0));
        assertTrue(lines.get(0).contains(c.real() ? "REAL" : "FAKE"));
        assertTrue(lines.get(1).startsWith("Expected: "));
        if (c.real()) {
            assertTrue(lines.get(1).contains("+") || lines.get(1).contains("->"), lines.get(1));
        }
        assertTrue(lines.get(2).startsWith("Deadline: "), lines.get(2));
        SimonChallenge fake = find(SimonQa.script("fake"), 0,
                SimonGeneratorTest.ctx(SimonPhase.THREE, EnumSet.allOf(Capability.class)), 2);
        assertFalse(fake.real());
        assertTrue(SimonQa.expected(fake).startsWith("IGNORE"));
    }
}
