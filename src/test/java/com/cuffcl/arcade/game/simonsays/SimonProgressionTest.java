package com.cuffcl.arcade.game.simonsays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.game.games.simonsays.SimonVoice;
import com.cuffcl.arcade.game.games.simonsays.challenge.Capability;
import com.cuffcl.arcade.game.games.simonsays.challenge.Requirement;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonChallenge;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonChallengeGenerator;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonPhase;
import java.util.EnumSet;
import org.junit.jupiter.api.Test;

/** The grades change what Simon asks, not only how fast; and his voice never overlaps itself. */
class SimonProgressionTest {

    /** Average complexity of 400 commands: steps, compound/sequence/memory share, fakes, time. */
    private record Profile(double compound, double memory, double fakes, double response) { }

    private static Profile profile(SimonPhase phase) {
        SimonChallengeGenerator g = new SimonChallengeGenerator(42);
        int compound = 0;
        int memory = 0;
        int fakes = 0;
        long response = 0;
        int n = 400;
        for (int i = 0; i < n; i++) {
            SimonChallenge c = g.next(SimonGeneratorTest.ctx(phase, EnumSet.allOf(Capability.class)));
            if (c.requirement() instanceof Requirement.All || c.requirement() instanceof Requirement.Sequence) {
                compound++;
            }
            if (c.requirement() instanceof Requirement.Remember || c.recallColor() != null || c.recallSlot() > 0) {
                memory++;
            }
            if (!c.real()) {
                fakes++;
            }
            response += c.responseTicks();
        }
        return new Profile(compound / (double) n, memory / (double) n, fakes / (double) n, response / (double) n);
    }

    @Test
    void harderGradesAskHarderThingsAndGiveLessTime() {
        Profile easy = profile(SimonPhase.ONE);
        Profile normal = profile(SimonPhase.TWO);
        Profile hard = profile(SimonPhase.THREE);
        Profile nightmare = profile(SimonPhase.FOUR);
        System.out.println("EASY " + easy + "\nNORMAL " + normal + "\nHARD " + hard + "\nNIGHTMARE " + nightmare);
        assertTrue(easy.fakes() < normal.fakes(), "more fakes from NORMAL on");
        assertTrue(easy.compound() <= normal.compound() && normal.compound() < nightmare.compound(),
                "compound commands grow");
        assertTrue(hard.memory() > easy.memory(), "memory tasks from HARD on");
        assertTrue(easy.response() > normal.response() && normal.response() > hard.response()
                && hard.response() > nightmare.response(), "less time each grade");
    }

    @Test
    void commandsAlwaysStartOnTimeAnnouncementsWaitFeedbackIsDropped() {
        SimonVoice voice = new SimonVoice();
        assertEquals(0, voice.book(100, 30, SimonVoice.Kind.ANNOUNCE), "free: speaks at once");
        assertEquals(32, voice.book(100, 20, SimonVoice.Kind.ANNOUNCE), "FINAL ROUND waits for the line before");
        assertEquals(0, voice.book(110, 10, SimonVoice.Kind.COMMAND), "a command is never delayed (text is paced to it)");
        assertEquals(-1, voice.book(110, 8, SimonVoice.Kind.FEEDBACK), "WRONG is dropped rather than talking over Simon");
        assertEquals(0, voice.book(200, 8, SimonVoice.Kind.FEEDBACK), "but plays when Simon is quiet");
        assertTrue(voice.busyUntil() >= 208);
    }
}
