package com.cuffcl.arcade.game.hexfall;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.game.games.hexfall.HexfallSupport;
import com.cuffcl.arcade.game.games.hexfall.HexfallSupport.Verdict;
import org.junit.jupiter.api.Test;

/**
 * Playtest: hold W, sprint and hammer SPACE, and stay up on the floor that should be gone. The server
 * decides support: whatever a client shows or claims, nobody stays up without a block under them for
 * longer than a jump, the double jump or their ping explains. Vanilla jump physics: 0.42 up, gravity
 * 0.08, drag 0.98.
 */
class HexfallSupportTest {

    /** Feet heights of a vanilla jump from y, one per tick until it lands back on y. */
    private static double[] jump(double y) {
        double[] out = new double[12];
        double v = 0.42;
        double h = y;
        for (int i = 0; i < out.length; i++) {
            h += v;
            v = (v - 0.08) * 0.98;
            out[i] = Math.max(y, h);
        }
        return out;
    }

    @Test
    void jumpSpamOnRealFloorIsNeverAHover() {
        HexfallSupport s = new HexfallSupport();
        long t = 0;
        for (int hop = 0; hop < 100; hop++) {
            assertEquals(Verdict.OK, s.update(t++, 101, true, true, 2));
            for (double y : jump(101)) {
                assertEquals(Verdict.OK, s.update(t++, y, false, false, 2), "mid-jump at tick " + t);
            }
        }
    }

    @Test
    void landingAndJumpInOneTickIsSeenThroughTheMovementPackets() {
        HexfallSupport s = new HexfallSupport();
        long t = 0;
        s.update(t++, 101, true, true, 0);
        for (int hop = 0; hop < 40; hop++) {
            double[] arc = jump(101);
            for (int i = 0; i < arc.length - 1; i++) {
                assertEquals(Verdict.OK, s.update(t++, arc[i], false, false, 0));
            }
            // the landing packet and the next jump arrive in the same tick: the tick only sees the air
            s.supportedAt(t, 101);
            assertEquals(Verdict.OK, s.update(t++, 101.42, false, false, 0));
        }
    }

    @Test
    void standingOnATileTheServerHasRemovedIsCorrectedOnceTheBlockChangeArrived() {
        HexfallSupport s = new HexfallSupport();
        s.update(0, 101, true, true, 4);
        int ok = 0;
        Verdict v = Verdict.OK;
        for (long t = 1; t < 40 && v == Verdict.OK; t++) {
            v = s.update(t, 101, false, true, 4);
            ok += v == Verdict.OK ? 1 : 0;
        }
        assertEquals(Verdict.HOVER, v, "on-ground over air");
        assertTrue(ok <= 4 + 3, "allowed only for the ping plus a little: " + ok + " ticks");
    }

    @Test
    void floatingWithoutComingDownIsCaughtEvenWithoutAGroundClaim() {
        HexfallSupport s = new HexfallSupport();
        s.update(0, 101, true, true, 2);
        Verdict v = Verdict.OK;
        long t = 1;
        for (; t < 80 && v == Verdict.OK; t++) {
            v = s.update(t, 101.3, false, false, 2);
        }
        assertEquals(Verdict.HOVER, v);
        assertTrue(t <= HexfallSupport.JUMP_AIR_TICKS + 4 + 2 + 2, "caught after a jump's worth of air: " + t);
    }

    @Test
    void theDoubleJumpAndARealFallAreNeverCorrected() {
        HexfallSupport s = new HexfallSupport();
        s.update(0, 101, true, true, 2);
        s.doubleJumped(3);
        // up 3.5 blocks and down again over 30 ticks
        double y = 101;
        double v = 0.85;
        for (long t = 1; t <= 30; t++) {
            y += v;
            v = (v - 0.08) * 0.98;
            assertEquals(Verdict.OK, s.update(t, Math.max(101, y), false, false, 2), "double jump tick " + t);
        }
        // the tile is gone: a fall of seven blocks to the next layer
        HexfallSupport fall = new HexfallSupport();
        fall.update(0, 101, true, true, 2);
        double fy = 101;
        double fv = 0;
        for (long t = 1; fy > 94; t++) {
            fv = (fv - 0.08) * 0.98;
            fy += fv;
            assertEquals(Verdict.OK, fall.update(t, fy, false, false, 2), "falling tick " + t);
        }
    }

    @Test
    void aClientThatWillNotComeDownIsPushedHarderEachTime() {
        HexfallSupport s = new HexfallSupport();
        assertEquals(0.05, s.correctionDrop(100), 1.0E-9);
        assertEquals(1.0, s.correctionDrop(120), 1.0E-9);
        assertEquals(0.05, s.correctionDrop(400), 1.0E-9, "a long time later it is a first correction again");
    }
}
