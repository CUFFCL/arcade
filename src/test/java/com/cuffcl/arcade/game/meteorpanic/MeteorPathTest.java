package com.cuffcl.arcade.game.meteorpanic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.game.games.meteorpanic.MeteorFall;
import com.cuffcl.arcade.util.Vec3;
import org.junit.jupiter.api.Test;

/** The meteor falls towards the exact impact point, accelerating, and touches down on the impact tick. */
class MeteorPathTest {

    @Test
    void fallEndsExactlyOnTheMarkedSpotAtTheImpactTick() {
        Vec3 impact = new Vec3(12.5, 64.8, -3.5);
        for (int fallTicks : new int[] {10, 18, 30}) {
            for (double angle = 0; angle < Math.PI * 2; angle += 0.7) {
                Vec3 start = MeteorFall.start(impact, 28, 7, angle);
                long impactTick = 500;
                double previousY = Double.MAX_VALUE;
                double previousStep = 0;
                Vec3 previous = start;
                for (long t = impactTick - fallTicks; t < impactTick; t++) {
                    Vec3 sent = MeteorFall.position(start, impact, MeteorFall.progressSentAt(t, impactTick, fallTicks));
                    assertTrue(sent.y() < previousY, "always falling");
                    double step = Math.sqrt(sent.distanceSquared(previous));
                    assertTrue(step >= previousStep - 1.0E-9, "accelerating");
                    // every point is on the straight line to the impact: it visibly heads for the marked spot
                    Vec3 toImpact = impact.subtract(start).normalize();
                    Vec3 toPoint = sent.subtract(start);
                    if (toPoint.lengthSquared() > 1.0E-9) {
                        assertEquals(1.0, toImpact.dot(toPoint.normalize()), 1.0E-9);
                    }
                    previousY = sent.y();
                    previousStep = step;
                    previous = sent;
                }
                Vec3 last = MeteorFall.position(start, impact,
                        MeteorFall.progressSentAt(impactTick - 1, impactTick, fallTicks));
                assertEquals(0, Math.sqrt(last.distanceSquared(impact)), 1.0E-9,
                        "the position sent on the tick before impact is the impact point (drawn one tick later)");
            }
        }
    }

    @Test
    void startsHighAboveAndToTheSide() {
        Vec3 impact = new Vec3(0, 64, 0);
        Vec3 start = MeteorFall.start(impact, 28, 7, 0);
        assertEquals(92, start.y(), 1.0E-9);
        assertEquals(7, start.x(), 1.0E-9);
    }
}
