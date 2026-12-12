package com.cuffcl.arcade.game.simonsays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.game.games.simonsays.SimonTuning;
import com.cuffcl.arcade.game.games.simonsays.SimonTypewriter;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class SimonTypewriterTest {

    private static List<SimonTypewriter.Frame> frames(SimonTypewriter t) {
        List<SimonTypewriter.Frame> out = new ArrayList<>();
        SimonTypewriter.Frame f;
        do {
            f = t.next();
            out.add(f);
        } while (!f.done() && out.size() < 500);
        return out;
    }

    @Test
    void prefixTypesLetterByLetterThenHoldsThenShowsTheCommand() {
        List<SimonTypewriter.Frame> f = frames(new SimonTypewriter("SIMON SAYS", "JUMP", 1, 3, 5));
        List<String> titles = f.stream().map(SimonTypewriter.Frame::title).toList();
        assertEquals(List.of("S", "SI", "SIM", "SIMO", "SIMON", "SIMON S", "SIMON SA", "SIMON SAY", "SIMON SAYS..."),
                titles.subList(0, 9), "a space appears together with the next letter");
        for (int i = 0; i < 9; i++) {
            assertEquals("", f.get(i).subtitle(), "the command stays hidden while the prefix types");
        }
        for (int i = 9; i < 14; i++) {
            assertEquals("SIMON SAYS...", f.get(i).title());
            assertEquals("", f.get(i).subtitle(), "dramatic beat");
        }
        assertEquals("JUM", f.get(14).subtitle());
        assertEquals("JUMP", f.get(15).subtitle());
        assertTrue(f.get(15).done());
        assertEquals("SIMON SAYS...", f.get(15).title(), "the prefix stays readable on top");
        assertEquals(16, new SimonTypewriter("SIMON SAYS", "JUMP", 1, 3, 5).totalTicks(), "under one second");
    }

    @Test
    void commandsWithoutPrefixSkipTheBeat() {
        List<SimonTypewriter.Frame> f = frames(new SimonTypewriter("", "DO NOT MOVE", 1, 3, 5));
        assertEquals("", f.get(0).title());
        assertEquals("DO N", f.get(0).subtitle(), "three letters per tick; spaces ride along");
        assertTrue(f.get(f.size() - 1).done());
        assertEquals("DO NOT MOVE", f.get(f.size() - 1).subtitle());
        assertTrue(f.size() <= 4);
        f.forEach(frame -> assertFalse(frame.prefixAdvanced()));
    }

    @Test
    void decoyPrefixesTypeTheSameWayAsTheRealOne() {
        List<SimonTypewriter.Frame> real = frames(new SimonTypewriter("SIMON SAYS", "SNEAK", 1, 3, 5));
        List<SimonTypewriter.Frame> fake = frames(new SimonTypewriter("SIMON SAID", "SNEAK", 1, 3, 5));
        assertEquals(real.size(), fake.size(), "decoys give no timing tell");
        assertEquals("SIMON SAID...", fake.get(fake.size() - 1).title());
    }

    @Test
    void latePhasesTypeFasterButStayReadable() {
        SimonTuning tuning = SimonTuning.defaults();
        int early = SimonTypewriter.forLevel("SIMON SAYS", "LOOK UP", 1, tuning).totalTicks();
        int late = SimonTypewriter.forLevel("SIMON SAYS", "LOOK UP", 4, tuning).totalTicks();
        assertTrue(late < early, early + " vs " + late);
        assertTrue(late >= 8, "still a visible typing effect: " + late);
        assertTrue(early <= 20, "never painfully slow: " + early);
    }
}
