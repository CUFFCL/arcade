package com.cuffcl.arcade.game.games.simonsays.challenge;

import com.cuffcl.arcade.game.ColorZone;
import com.cuffcl.arcade.util.Vec3;

/** Arena geometry the evaluator needs, implemented by the game (and by fakes in tests). */
public interface ArenaQuery {

    /** Colour zone the player stands on, or {@code null}. */
    ColorZone zoneAt(double x, double y, double z);

    Vec3 center();

    /** Players within this horizontal distance count as "at the centre". */
    double centerRadius();

    /** Players beyond this horizontal distance count as "at the edge". */
    double edgeRadius();

    /** Radius of the circle/ring, or {@code NaN} when not configured. */
    double circleRadius();

    /** Simon's head position (look targets). */
    Vec3 simon();

    /** Centre of the current marked zone, or {@code null}. */
    Vec3 marker();

    double markerRadius();
}
