package com.cuffcl.arcade.cinematic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.util.Vec3;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Real map, Void Gaze: a pan between two clear spots went through a pillar for a second, the screen all stone. */
class CameraRouteTest {

    private static CinematicScript.Keyframe at(int tick, double x) {
        return new CinematicScript.Keyframe(tick, new Vec3(x, 0, 0), 0, 0);
    }

    @Test
    void aPanThroughAWallBecomesACutAcrossIt() {
        Scene.SolidAt pillar = (x, y, z) -> x >= 4 && x <= 6;
        List<Integer> cuts = new ArrayList<>();
        List<CinematicScript.Keyframe> routed = Scene.routeAroundWalls(List.of(at(0, 0), at(40, 10)), 60, pillar, cuts);
        assertEquals(1, cuts.size(), "one cut");
        CinematicScript script = new CinematicScript(60, routed, List.of(), List.of());
        for (int t = 0; t <= 40; t++) {
            assertFalse(pillar.at(script.poseAt(t).position().x(), 0, 0), "inside the pillar at tick " + t);
        }
        assertEquals(10, script.poseAt(40).position().x(), 1.0E-9, "still ends where the shot ended");
        assertEquals(0, script.poseAt(0).position().x(), 1.0E-9, "still starts where it started");
    }

    @Test
    void aClearPanIsLeftAlone() {
        List<Integer> cuts = new ArrayList<>();
        List<CinematicScript.Keyframe> frames = List.of(at(0, 0), at(40, 10));
        assertEquals(frames, Scene.routeAroundWalls(frames, 60, (x, y, z) -> false, cuts));
        assertTrue(cuts.isEmpty());
    }

    @Test
    void laterShotsAreKept() {
        Scene.SolidAt pillar = (x, y, z) -> x >= 4 && x <= 6;
        List<Integer> cuts = new ArrayList<>();
        List<CinematicScript.Keyframe> routed = Scene.routeAroundWalls(List.of(at(0, 0), at(40, 10), at(80, 20)), 100, pillar, cuts);
        CinematicScript script = new CinematicScript(100, routed, List.of(), List.of());
        assertEquals(20, script.poseAt(80).position().x(), 1.0E-9);
    }
}
