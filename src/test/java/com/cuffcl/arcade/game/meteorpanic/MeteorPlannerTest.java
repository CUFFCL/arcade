package com.cuffcl.arcade.game.meteorpanic;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.game.games.meteorpanic.MeteorPlanner;
import com.cuffcl.arcade.game.games.meteorpanic.MeteorTuning;
import com.cuffcl.arcade.util.Vec3;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class MeteorPlannerTest {

    private final MeteorTuning t = MeteorTuning.defaults();

    private static List<Vec3> floor(int size) {
        List<Vec3> out = new ArrayList<>();
        for (int x = -size; x <= size; x++) {
            for (int z = -size; z <= size; z++) {
                out.add(new Vec3(x + 0.5, 64, z + 0.5));
            }
        }
        return out;
    }

    @Test
    void wavesGrowWithTime() {
        Random r = new Random(1);
        for (int i = 0; i < 200; i++) {
            int early = MeteorPlanner.meteorsPerWave(10, 4, t, r);
            int middle = MeteorPlanner.meteorsPerWave(60, 4, t, r);
            int late = MeteorPlanner.meteorsPerWave(150, 4, t, r);
            assertTrue(early >= 1 && early <= 2);
            assertTrue(middle >= 3 && middle <= 5);
            assertTrue(late >= 5);
        }
        assertTrue(MeteorPlanner.warningTicks(0, t) > MeteorPlanner.warningTicks(200, t));
        assertTrue(MeteorPlanner.warningTicks(200, t) >= t.warningMinTicks());
    }

    @Test
    void strikesRespectCoverageAndSpacing() {
        List<Vec3> floor = floor(12);
        Random r = new Random(2);
        for (int i = 0; i < 300; i++) {
            List<MeteorPlanner.Strike> strikes = MeteorPlanner.planWave(100, floor, List.of(new Vec3(0, 64, 0)), 20, 3.5, t, r);
            double area = 0;
            for (MeteorPlanner.Strike s : strikes) {
                area += Math.PI * s.radius() * s.radius();
            }
            assertTrue(area <= t.maxCoverage() * floor.size() + Math.PI * 3.5 * 3.5, "coverage bounded");
            for (int a = 0; a < strikes.size(); a++) {
                for (int b = a + 1; b < strikes.size(); b++) {
                    double dx = strikes.get(a).x() - strikes.get(b).x();
                    double dz = strikes.get(a).z() - strikes.get(b).z();
                    assertTrue(Math.sqrt(dx * dx + dz * dz) >= 3.5 * 1.6 - 1.0E-9);
                }
            }
        }
    }

    @Test
    void everyStrikeCanBeEscapedWithinItsWarning() {
        List<Vec3> floor = floor(15);
        Random r = new Random(3);
        for (int i = 0; i < 300; i++) {
            List<MeteorPlanner.Strike> strikes = MeteorPlanner.planWave(0, floor, List.of(), 5, 3.5, t, r);
            for (MeteorPlanner.Strike s : strikes) {
                assertTrue(MeteorPlanner.escapable(s.x(), s.z(), List.of(s), t.warningMinTicks()),
                        "even standing in the centre, the edge is reachable before impact");
            }
        }
    }

    @Test
    void safeZonesAreReachableForEveryPlayer() {
        List<Vec3> floor = floor(30);
        Random r = new Random(4);
        for (int i = 0; i < 200; i++) {
            List<Vec3> players = new ArrayList<>();
            for (int p = 0; p < 12; p++) {
                players.add(floor.get(r.nextInt(floor.size())));
            }
            List<Vec3> zones = MeteorPlanner.safeZones(floor, players, 1, 3.0, 40, r);
            double reach = 40 * MeteorTuning.WALK_SPEED + 3.0;
            for (Vec3 p : players) {
                boolean ok = false;
                for (Vec3 z : zones) {
                    ok |= z.horizontalDistanceSquared(p) <= reach * reach;
                }
                assertTrue(ok, "no extinction event may be unwinnable for anyone");
            }
        }
    }

    @Test
    void zoneMembership() {
        List<Vec3> zones = List.of(new Vec3(0, 64, 0));
        assertTrue(MeteorPlanner.inAnyZone(2, 2, zones, 3));
        // Safe zones are drawn as square glass discs: the corner of the glass is safe, beyond it is not.
        assertTrue(MeteorPlanner.inAnyZone(3, 3, zones, 3), "standing on the corner of the safe glass");
        assertTrue(MeteorPlanner.inAnyZone(-2.9, 2.9, zones, 3));
        assertFalse(MeteorPlanner.inAnyZone(3.2, 0, zones, 3));
        assertFalse(MeteorPlanner.inAnyZone(0, -3.2, zones, 3));
        assertFalse(MeteorPlanner.inAnyZone(3.2, 3.2, zones, 3));
        MeteorPlanner.Strike s = new MeteorPlanner.Strike(0, 0, 3, 0);
        assertTrue(s.covers(2.5, 0, 0.2));
        assertFalse(s.covers(2.9, 0, 0.2), "edge forgiveness");
    }
}
