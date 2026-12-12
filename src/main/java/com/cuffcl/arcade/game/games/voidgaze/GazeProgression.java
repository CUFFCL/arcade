package com.cuffcl.arcade.game.games.voidgaze;

/**
 * How the Eye evolves over a Void Gaze match. Pure, so the whole curve can be tested.
 *
 * <ul>
 *   <li>EARLY (the first {@link #MID_FROM} gazes): one Eye where the arena put it, a fixed stare
 *       while it is open. Lots of cover is usable; the forgiving start.</li>
 *   <li>MID: between gazes the Eye glides a sixth of the way round the arena (a new viewing angle,
 *       shown by a slow glide, never a jump) and while open it sweeps slowly to one side.</li>
 *   <li>LATE (from {@link #LATE_FROM} gazes): it glides a quarter round and sweeps faster, the sweep
 *       direction alternating gaze by gaze.</li>
 *   <li>OVERTIME: a second Eye opens on the far side and both stare without closing, sweeping in
 *       opposite directions; cover destroyed by camping no longer comes back (see VoidGazeGame).</li>
 * </ul>
 *
 * Sweep speeds are given as blocks per tick at the edge of the arena, so a big arena does not get a
 * faster sweep at its rim than a small one; few players left make overtime gentler.
 */
public final class GazeProgression {

    public enum Phase { EARLY, MID, LATE, OVERTIME }

    public static final int MID_FROM = 3;
    public static final int LATE_FROM = 6;
    /** Fastest sweep ever, in degrees per tick (readable: a full turn takes at least 18 s). */
    public static final double MAX_SWEEP_DEGREES = 1.0;

    private GazeProgression() {
    }

    public static Phase phase(int gazesSurvived, boolean overtime) {
        if (overtime) {
            return Phase.OVERTIME;
        }
        if (gazesSurvived >= LATE_FROM) {
            return Phase.LATE;
        }
        return gazesSurvived >= MID_FROM ? Phase.MID : Phase.EARLY;
    }

    /** Degrees the Eye glides round the arena between two gazes. */
    public static double glideDegrees(Phase phase) {
        return switch (phase) {
            case EARLY, OVERTIME -> 0;
            case MID -> 60;
            case LATE -> 90;
        };
    }

    /**
     * Sweep while open, radians per tick (unsigned), from the speed at the arena's edge.
     *
     * @param edgeSpeedMid  blocks per tick at the edge in MID
     * @param edgeSpeedLate blocks per tick at the edge in LATE and OVERTIME
     * @param alive         players still in (overtime with three or fewer is slower)
     */
    public static double sweep(Phase phase, double innerRadius, double edgeSpeedMid, double edgeSpeedLate, int alive) {
        double edge = switch (phase) {
            case EARLY -> 0;
            case MID -> edgeSpeedMid;
            case LATE -> edgeSpeedLate;
            case OVERTIME -> edgeSpeedLate * (alive <= 3 ? 0.75 : 1.0);
        };
        double radians = edge / Math.max(4, innerRadius);
        return Math.min(Math.toRadians(MAX_SWEEP_DEGREES), radians);
    }

    /** Cone of the second Eye in overtime: narrower when few players are left. */
    public static double secondEyeCone(double cone, int alive) {
        return alive <= 3 ? cone * 0.7 : cone * 0.85;
    }
}
