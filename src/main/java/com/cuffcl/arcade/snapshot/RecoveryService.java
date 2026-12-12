package com.cuffcl.arcade.snapshot;

import com.cuffcl.arcade.ArcadeCore;
import com.cuffcl.arcade.arena.Arena;
import java.util.Collection;
import java.util.Optional;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/**
 * Restores players whose snapshot journal is still on disk: after a crash, after disconnecting
 * mid-event, or after dying in an arena when the event had already ended.
 */
public final class RecoveryService {

    private final ArcadeCore core;

    public RecoveryService(ArcadeCore core) {
        this.core = core;
    }

    /** Checks for and applies a pending recovery. Main thread. */
    public void check(Player player) {
        if (!core.journal().has(player.getUniqueId()) || core.sessions().sessionOf(player) != null) {
            return;
        }
        core.journal().read(player.getUniqueId()).whenCompleteAsync((snapshot, ex) -> {
            if (ex != null) {
                core.logger().log(Level.SEVERE, "Could not read recovery snapshot of " + player.getName()
                        + "; it is kept on disk for staff review", ex);
                return;
            }
            if (snapshot.isPresent() && player.isOnline() && !player.isDead()
                    && core.sessions().sessionOf(player) == null) {
                recover(player, snapshot.get());
            }
        }, core.mainThread());
    }

    void recover(Player player, PlayerSnapshot snapshot) {
        SnapshotService snapshots = core.snapshots();
        Optional<String> restored = snapshots.restoredMarker(player);
        boolean alreadyRestored = restored.isPresent() && restored.get().equals(snapshot.sessionId());
        if (alreadyRestored) {
            snapshots.clearArenaModifiers(player);
            if (isInsideAnyArena(player.getLocation())) {
                returnHome(player, snapshot);
                player.sendMessage(core.messages().prefixed("recovery.returned"));
                core.logger().info("Returning " + player.getName() + " home after leaving event " + snapshot.sessionId());
            } else {
                core.journal().delete(snapshot.playerId(), snapshot.sessionId());
                core.logger().info(player.getName() + " is already back in their own world after event " + snapshot.sessionId());
            }
            return;
        }
        boolean verified = snapshots.restoreState(player, snapshot);
        returnHome(player, snapshot);
        player.sendMessage(core.messages().prefixed("recovery.restored"));
        core.logger().info("Recovered own state of " + player.getName() + " from journal (session "
                + snapshot.sessionId() + ", verified=" + verified + ")");
    }

    private void returnHome(Player player, PlayerSnapshot snapshot) {
        Location destination = core.snapshots().returnLocation(snapshot);
        core.teleporter().teleport(player, destination).whenCompleteAsync((ok, ex) -> {
            if (Boolean.TRUE.equals(ok) && ex == null) {
                core.committer().commit(snapshot.playerId(), snapshot.sessionId());
            } else {
                core.logger().severe("Recovery teleport failed for " + player.getName()
                        + "; snapshot kept, will retry on next join");
            }
        }, core.mainThread());
    }

    /**
     * Whether the location is in an arena's column: inside, around, above or anywhere below it. A
     * spectator who quit while floating far below the arena is in its void, not on the main world.
     */
    static boolean isInsideAnyArena(Location location, Collection<Arena> arenas) {
        for (Arena arena : arenas) {
            if (location.getWorld() != null && location.getWorld().getName().equals(arena.worldName())
                    && arena.bounds().expand(48).containsColumn(location.getX(), location.getZ())) {
                return true;
            }
        }
        return false;
    }

    private boolean isInsideAnyArena(Location location) {
        return isInsideAnyArena(location, core.arenas().all());
    }

    /** Recovers every online player with a pending journal (startup after reload). */
    public void checkOnline() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            check(player);
        }
    }
}
