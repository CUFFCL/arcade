package com.cuffcl.arcade.session;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Logger;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent;

/**
 * Performs arcade-initiated teleports and remembers them, so the teleport guard can tell our own
 * teleports apart from teleports caused by other plugins or commands.
 */
public final class ArcadeTeleporter {

    private static final Logger LOGGER = Logger.getLogger("Arcade");

    private final Map<UUID, Integer> pending = new HashMap<>();
    private final Map<UUID, Location> expected = new HashMap<>();

    /** Asynchronous chunk-loading teleport. Completes on the main thread. */
    public CompletableFuture<Boolean> teleport(Player player, Location destination) {
        UUID id = player.getUniqueId();
        pending.merge(id, 1, Integer::sum);
        CompletableFuture<Boolean> future;
        try {
            future = player.teleportAsync(destination, PlayerTeleportEvent.TeleportCause.PLUGIN);
        } catch (RuntimeException ex) {
            // Server implementations without asynchronous teleports fall back to a synchronous one.
            LOGGER.fine("Asynchronous teleport unavailable (" + ex.getClass().getSimpleName() + "), teleporting synchronously");
            try {
                return CompletableFuture.completedFuture(
                        player.teleport(destination, PlayerTeleportEvent.TeleportCause.PLUGIN));
            } catch (RuntimeException syncFailure) {
                return CompletableFuture.failedFuture(syncFailure);
            } finally {
                release(id);
            }
        }
        return future.whenComplete((ok, ex) -> release(id));
    }

    /** Synchronous teleport, used on shutdown and for tiny in-arena corrections. */
    public boolean teleportNow(Player player, Location destination) {
        UUID id = player.getUniqueId();
        pending.merge(id, 1, Integer::sum);
        try {
            return player.teleport(destination, PlayerTeleportEvent.TeleportCause.PLUGIN);
        } finally {
            release(id);
        }
    }

    private void release(UUID id) {
        pending.computeIfPresent(id, (k, v) -> v <= 1 ? null : v - 1);
    }

    /** True while an arcade teleport of this player is in flight. */
    public boolean isOwnTeleport(Player player) {
        return pending.containsKey(player.getUniqueId());
    }

    /**
     * The arcade changed a move event's destination (movement lock); Paper carries that out as a
     * teleport with cause PLUGIN, which must not be mistaken for another plugin's teleport.
     */
    public void expect(Player player, Location destination) {
        expected.put(player.getUniqueId(), destination.clone());
    }

    /** Whether a teleport to {@code to} is the arcade's own (in flight, or an expected move correction). */
    public boolean isOwnTeleport(Player player, Location to) {
        if (isOwnTeleport(player)) {
            return true;
        }
        Location wanted = expected.remove(player.getUniqueId());
        return wanted != null && to != null && wanted.getWorld() != null && wanted.getWorld().equals(to.getWorld())
                && wanted.distanceSquared(to) < 1.0E-6;
    }
}
