package com.cuffcl.arcade.game.games.pulsetiles;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The Pulse Tiles push: one knockback (no damage) per player, then a cooldown. Pure; the game
 * turns uses into knockback, sounds and the item's cooldown overlay.
 */
public final class PushAbility {

    private final int cooldownTicks;
    private final Map<UUID, Long> readyAt = new HashMap<>();

    public PushAbility(int cooldownTicks) {
        this.cooldownTicks = cooldownTicks;
    }

    public int cooldownTicks() {
        return cooldownTicks;
    }

    public boolean ready(UUID player, long now) {
        return now >= readyAt.getOrDefault(player, Long.MIN_VALUE);
    }

    /** Uses the push if it is ready; returns false (and changes nothing) while cooling down. */
    public boolean use(UUID player, long now) {
        if (!ready(player, now)) {
            return false;
        }
        readyAt.put(player, now + cooldownTicks);
        return true;
    }

    /** Whole seconds until the push is ready again (rounded up), 0 when ready. */
    public int secondsLeft(UUID player, long now) {
        Long at = readyAt.get(player);
        if (at == null) {
            // never used: ready (Long.MIN_VALUE - now overflowed into "1717986918s" on the action bar)
            return 0;
        }
        long left = at - now;
        return left <= 0 ? 0 : (int) ((left + 19) / 20);
    }

    /** The tick the push becomes ready, or {@code Long.MIN_VALUE} if it was never used. */
    public long readyAt(UUID player) {
        return readyAt.getOrDefault(player, Long.MIN_VALUE);
    }

    public void forget(UUID player) {
        readyAt.remove(player);
    }

    /**
     * Knockback velocity (x, y, z) for a push from {@code from} towards {@code to}: horizontal
     * {@code strength} away from the pusher plus a small lift, so it moves a player off a tile
     * (about four blocks) without launching them across the arena.
     */
    public static double[] knockback(double fromX, double fromZ, double toX, double toZ, double strength, double lift,
                                      double fallbackX, double fallbackZ) {
        double dx = toX - fromX;
        double dz = toZ - fromZ;
        double length = Math.sqrt(dx * dx + dz * dz);
        if (length < 1.0E-3) {
            dx = fallbackX;
            dz = fallbackZ;
            length = Math.sqrt(dx * dx + dz * dz);
            if (length < 1.0E-3) {
                dx = 1;
                dz = 0;
                length = 1;
            }
        }
        return new double[] {dx / length * strength, lift, dz / length * strength};
    }
}
