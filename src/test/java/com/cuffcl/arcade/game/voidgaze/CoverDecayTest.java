package com.cuffcl.arcade.game.voidgaze;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.cuffcl.arcade.game.games.voidgaze.CoverDecay;
import com.cuffcl.arcade.game.games.voidgaze.GazeTuning;
import com.cuffcl.arcade.util.Vec3;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Void Gaze anti-camping: SAFE, WARNING, DESTABILIZING, GONE, and back after moving. */
class CoverDecayTest {

    private final GazeTuning tuning = GazeTuning.defaults();
    private final UUID player = UUID.randomUUID();

    /** Updates every 5 ticks (as the game does) and records each stage change with its tick. */
    private static List<String> run(CoverDecay decay, UUID id, long from, long to, Vec3 at) {
        List<String> changes = new ArrayList<>();
        for (long t = from; t <= to; t += 5) {
            CoverDecay.Stage s = decay.update(id, at, t);
            if (s != null) {
                changes.add(s + "@" + t);
            }
        }
        return changes;
    }

    @Test
    void campingProgressesThroughEveryStageOnTime() {
        CoverDecay decay = new CoverDecay(tuning.cover());
        List<String> changes = run(decay, player, 0, 200, new Vec3(10, 64, 10));
        // camp 5 s -> warning, +1.5 s -> destabilising (countdown, MOVE!), +1.5 s -> gone at 8 s
        assertEquals(List.of("WARNING@100", "DESTABILIZING@130", "GONE@160"), changes);
        assertEquals(CoverDecay.Stage.SAFE, decay.stage(player), "after the cover is gone the timer starts over");
    }

    @Test
    void shufflingInsideTheRadiusIsStillCamping() {
        CoverDecay decay = new CoverDecay(tuning.cover());
        List<String> changes = new ArrayList<>();
        for (long t = 0; t <= 120; t += 5) {
            double wiggle = (t / 5) % 2 == 0 ? 0 : 3.5;
            CoverDecay.Stage s = decay.update(player, new Vec3(10 + wiggle, 64, 10), t);
            if (s != null) {
                changes.add(s + "@" + t);
            }
        }
        assertEquals(List.of("WARNING@100"), changes);
    }

    @Test
    void movingAwayCalmsTheCoverAndRestartsTheTimer() {
        CoverDecay decay = new CoverDecay(tuning.cover());
        run(decay, player, 0, 150, new Vec3(0, 64, 0));
        assertEquals(CoverDecay.Stage.DESTABILIZING, decay.stage(player));
        assertEquals(CoverDecay.Stage.SAFE, decay.update(player, new Vec3(8, 64, 0), 155));
        assertNull(decay.update(player, new Vec3(8, 64, 0), 160));
        assertEquals(5, decay.campedTicks(player, 160));
        List<String> later = run(decay, player, 165, 260, new Vec3(8, 64, 0));
        assertEquals(List.of("WARNING@255"), later, "a full new camping period is needed at the new spot");
    }

    @Test
    void rotatingBetweenCoverNeverDecays() {
        CoverDecay decay = new CoverDecay(tuning.cover());
        Vec3[] spots = {new Vec3(0, 64, 0), new Vec3(8, 64, 0), new Vec3(8, 64, 8)};
        for (long t = 0; t < 2000; t += 5) {
            Vec3 at = spots[(int) (t / 80) % spots.length];
            CoverDecay.Stage s = decay.update(player, at, t);
            assertEquals(true, s == null || s == CoverDecay.Stage.SAFE, "stage " + s + " at " + t);
        }
    }

    @Test
    void leaversAreForgotten() {
        CoverDecay decay = new CoverDecay(tuning.cover());
        run(decay, player, 0, 120, new Vec3(0, 64, 0));
        decay.forget(player);
        assertEquals(0, decay.tracked());
        assertEquals(CoverDecay.Stage.SAFE, decay.stage(player));
    }
}
