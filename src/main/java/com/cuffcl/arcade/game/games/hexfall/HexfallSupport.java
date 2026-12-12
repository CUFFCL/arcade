package com.cuffcl.arcade.game.games.hexfall;

import java.util.Locale;

/**
 * Server-side support check for one Hexfall player: the server, not the client, decides whether a
 * player is held up by the floor. Fed once per tick with what the server sees (feet height, whether
 * any block collides right under the full hitbox, whether the client claims to be on the ground),
 * it reports HOVER when a player stays up without anything under them for longer than any jump,
 * ping or the double jump can explain. Pure, so the rule can be tested tick by tick.
 *
 * <p>Two ways to hover are caught: standing on a block the server has already removed (the client
 * says "on the ground", the server has air under the whole hitbox) and staying in the air without
 * coming down (client-side flight, a stale block, any movement trick). A player who is really
 * falling or jumping is never touched.
 */
public final class HexfallSupport {

    /** Vanilla jump: 0.42 up, gravity 0.08, drag 0.98, about 12 ticks to land at the take-off height. */
    public static final int JUMP_AIR_TICKS = 12;
    /** The double jump (0.85 up) keeps a player up for about 25 ticks; the extra allowance after one. */
    public static final int DOUBLE_JUMP_AIR_TICKS = 30;
    /** A player who came down at least this far since the last support is falling, not hovering. */
    public static final double FALLEN = 0.6;

    public enum Verdict { OK, HOVER }

    private long lastSupportTick = Long.MIN_VALUE;
    private double supportY = Double.NaN;
    private int groundOverAir;
    private long lastDoubleJump = Long.MIN_VALUE;
    private String reason = "";

    /** The double jump was used this tick: the air allowance is extended once. */
    public void doubleJumped(long tick) {
        lastDoubleJump = tick;
    }

    private long lastCorrection = Long.MIN_VALUE;
    private int corrections;

    /**
     * A movement packet the server found supported: several packets can arrive in one tick (a landing
     * and the next jump together), and the tick alone would only ever see the player in the air.
     */
    public void supportedAt(long tick, double y) {
        lastSupportTick = tick;
        supportY = y;
        groundOverAir = 0;
    }

    /**
     * How far down a correction moves the player: a nudge the first time (enough for a client that only
     * still showed a dropped tile), a full block when the same player needs another correction soon
     * after (a client that will not come down on its own).
     */
    public double correctionDrop(long tick) {
        boolean repeated = lastCorrection != Long.MIN_VALUE && tick - lastCorrection <= 60;
        corrections = repeated ? corrections + 1 : 1;
        lastCorrection = tick;
        return corrections == 1 ? 0.05 : 1.0;
    }

    /** Forget the history (after a correction or a teleport). */
    public void reset(long tick, double y) {
        lastSupportTick = tick;
        supportY = y;
        groundOverAir = 0;
    }

    public String reason() {
        return reason;
    }

    public long airTicks(long tick) {
        return lastSupportTick == Long.MIN_VALUE ? 0 : tick - lastSupportTick;
    }

    /**
     * @param tick        server tick
     * @param y           feet height the server has for the player
     * @param supported   a block collides right under the full 0.6 x 0.6 hitbox (server blocks)
     * @param clientGround the client claims to be on the ground
     * @param pingTicks   the player's ping in ticks (round trip)
     */
    public Verdict update(long tick, double y, boolean supported, boolean clientGround, int pingTicks) {
        if (lastSupportTick == Long.MIN_VALUE || supported) {
            lastSupportTick = tick;
            supportY = y;
            groundOverAir = 0;
            return Verdict.OK;
        }
        // standing on something the server does not have: allowed only until the block change reached
        // the client (one way, plus jitter)
        groundOverAir = clientGround ? groundOverAir + 1 : 0;
        int latency = Math.max(0, pingTicks) + 3;
        if (groundOverAir > latency) {
            reason = "on-ground over air for " + groundOverAir + " ticks (allowed " + latency + ")";
            return Verdict.HOVER;
        }
        long air = tick - lastSupportTick;
        boolean fell = y < supportY - FALLEN;
        long allowed = JUMP_AIR_TICKS + 4L + pingTicks
                + (lastDoubleJump != Long.MIN_VALUE && tick - lastDoubleJump <= DOUBLE_JUMP_AIR_TICKS + 10 ? DOUBLE_JUMP_AIR_TICKS : 0);
        if (!fell && air > allowed) {
            reason = String.format(Locale.ROOT, "up without support for %d ticks (allowed %d), y %.2f vs %.2f at last support",
                    air, allowed, y, supportY);
            return Verdict.HOVER;
        }
        if (fell) {
            // really coming down: measure any later hover from here
            supportY = Math.min(supportY, y + FALLEN);
            lastSupportTick = Math.max(lastSupportTick, tick - JUMP_AIR_TICKS);
        }
        return Verdict.OK;
    }
}
