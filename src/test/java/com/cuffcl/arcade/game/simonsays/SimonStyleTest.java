package com.cuffcl.arcade.game.simonsays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.game.games.simonsays.SimonStyle;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonPhase;
import java.util.EnumSet;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * The red-font trick: colour never tells a real command from a fake one. The style is picked without
 * knowing whether the command is real (the method has no such input), so real and fake commands get
 * exactly the same mix of looks; from HARD on red, threatening looks are common for both.
 */
class SimonStyleTest {

    @Test
    void easyAndNormalStayCalmAndReadable() {
        Random r = new Random(1);
        for (int i = 0; i < 200; i++) {
            assertEquals(SimonStyle.CLASSIC, SimonStyle.pick(SimonPhase.ONE, r));
            assertEquals(SimonStyle.CLASSIC, SimonStyle.pick(SimonPhase.TWO, r));
        }
    }

    @Test
    void fromHardOnEveryLookIsUsedSoPlayersMustReadThePrefix() {
        for (SimonPhase phase : new SimonPhase[] {SimonPhase.THREE, SimonPhase.FOUR, SimonPhase.FINAL}) {
            Random r = new Random(phase.ordinal());
            Set<SimonStyle> seen = EnumSet.noneOf(SimonStyle.class);
            int red = 0;
            for (int i = 0; i < 500; i++) {
                SimonStyle s = SimonStyle.pick(phase, r);
                seen.add(s);
                red += s == SimonStyle.ALL_RED || s == SimonStyle.FLICKER || s == SimonStyle.INVERTED ? 1 : 0;
            }
            assertEquals(EnumSet.allOf(SimonStyle.class), seen, phase.name());
            assertTrue(red > 200, "red commands are common at " + phase + ": " + red);
        }
    }

    @Test
    void theFlickerAlternatesWhileTyping() {
        assertTrue(!SimonStyle.FLICKER.prefix("SIMON", 0).equals(SimonStyle.FLICKER.prefix("SIMON", 2)));
        assertEquals(SimonStyle.CLASSIC.prefix("SIMON", 0), SimonStyle.CLASSIC.prefix("SIMON", 2));
    }
}
