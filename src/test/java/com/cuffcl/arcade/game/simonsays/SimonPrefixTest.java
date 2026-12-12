package com.cuffcl.arcade.game.simonsays;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.game.games.simonsays.challenge.SimonChallenge;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonChallengeGenerator;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Only the exact "SIMON SAYS" prefix makes a command real; the fakes get closer as the game goes on. */
class SimonPrefixTest {

    @Test
    void onlyTheExactPrefixIsReal() {
        assertTrue(SimonChallenge.isReal("SIMON SAYS JUMP"));
        assertTrue(SimonChallenge.isReal("SIMON SAYS LOOK UP AND JUMP"));
        for (String fake : List.of("SIMON SAYSJUMP", "SIMON SAYSXYZ JUMP", "SIMON SAY JUMP", "SIMON SAID JUMP",
                "S1MON SAYS JUMP", "SIM0N SAYS JUMP", "S1M0N SAYS JUMP", "LIMON SAYS JUMP", "XIMON SAYS JUMP",
                "CAPTAIN SIMON SAYS JUMP", "MR SIMON SAYS JUMP", "SAYS SIMON JUMP", "SIMON SAYS", "SIMON SAYS ",
                "simon says jump", " SIMON SAYS JUMP", "SIMON  SAYS JUMP", "", "JUMP")) {
            assertFalse(SimonChallenge.isReal(fake), fake);
        }
    }

    @Test
    void noFakePrefixIsEverAcceptedAsReal() {
        List<String> all = new ArrayList<>();
        for (int level = 1; level <= 5; level++) {
            all.addAll(SimonChallengeGenerator.decoyPrefixes(level));
        }
        for (String prefix : all) {
            String text = prefix.isEmpty() ? "JUMP" : prefix + " JUMP";
            assertFalse(SimonChallenge.isReal(text), text);
        }
        for (String wanted : List.of("LIMON SAYS", "XIMON SAYS", "S1MON SAYS", "SIM0N SAYS", "S1M0N SAYS", "SIMON SAY",
                "SIMON SAID", "SIMON WANTS YOU TO", "SIMON TELLS YOU TO", "SIMON THINKS YOU SHOULD", "SAYS SIMON",
                "PLEASE", "THE COMMAND IS", "DO THIS", "COMMAND:", "CAPTAIN SIMON SAYS", "MR SIMON SAYS")) {
            assertTrue(all.contains(wanted), "used at some difficulty: " + wanted);
        }
    }

    @Test
    void theFakesGetCloserWithDifficultyAndStayReadable() {
        List<String> easy = SimonChallengeGenerator.decoyPrefixes(1);
        assertTrue(easy.stream().noneMatch(p -> p.contains("SIMON")), "EASY fakes are obvious: " + easy);
        assertTrue(SimonChallengeGenerator.decoyPrefixes(2).contains("SIMON SAID"), "NORMAL: close wording");
        assertTrue(SimonChallengeGenerator.decoyPrefixes(3).contains("S1MON SAYS"), "HARD: digit look-alikes");
        assertTrue(SimonChallengeGenerator.decoyPrefixes(5).containsAll(SimonChallengeGenerator.decoyPrefixes(4)));
        for (int level = 1; level <= 5; level++) {
            for (String p : SimonChallengeGenerator.decoyPrefixes(level)) {
                assertTrue(p.chars().allMatch(ch -> ch < 128), "plain ASCII only, no look-alike letters: " + p);
            }
        }
    }
}
