package com.cuffcl.arcade.game.meteorpanic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.game.games.meteorpanic.MeteorPanicGame;
import org.junit.jupiter.api.Test;

/** The meteor must not land on screen after the impact was applied (it used to arrive a tick late). */
class MeteorFallTimingTest {

    @Test
    void meteorLandsOnScreenAtTheImpactTick() {
        int fallTicks = 18;
        for (long left = 40; left >= 3; left--) {
            if (!MeteorPanicGame.startsFalling(left, fallTicks)) {
                continue;
            }
            // spawned at `left`, glide starts next tick, the client draws one tick after the server
            long glideStart = left - 1;
            long arrivesOnServer = glideStart - MeteorPanicGame.fallDuration(left);
            long visibleAt = arrivesOnServer - 1;
            assertEquals(0, visibleAt, "visible landing at the impact tick, spawned " + left + " ticks before");
            break;
        }
        assertTrue(MeteorPanicGame.startsFalling(20, fallTicks));
        assertFalse(MeteorPanicGame.startsFalling(21, fallTicks));
        assertEquals(18, MeteorPanicGame.fallDuration(20));
    }
}
