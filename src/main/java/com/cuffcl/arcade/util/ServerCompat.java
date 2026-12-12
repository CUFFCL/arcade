package com.cuffcl.arcade.util;

import io.papermc.paper.scoreboard.numbers.NumberFormat;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;

/**
 * Capability detection for optional server features. Probes run once; when a server
 * implementation lacks a feature the arcade falls back to a simpler presentation instead of
 * failing.
 */
public final class ServerCompat {

    private static Boolean scoreFormatting;
    private static boolean perPlayerVisibility = true;
    private static boolean billboards = true;
    private static boolean playerDataSaving = true;
    private static boolean blockDamage = true;
    private static boolean chunkSent = true;

    private ServerCompat() {
    }

    /**
     * Writes the player's current data (inventory, position, game mode...) to disk now. A restored
     * own state only exists in memory until the server's next player-data save; a recovery
     * journal may only be deleted after this succeeded, or a crash in between would lose both.
     * Returns false when the write failed (the caller keeps the journal); a server implementation
     * without the call is treated as success, as before.
     */
    public static boolean savePlayerData(Player player) {
        if (!playerDataSaving) {
            return true;
        }
        try {
            player.saveData();
            return true;
        } catch (UnsupportedOperationException ex) {
            playerDataSaving = false;
            Logger.getLogger("Arcade").info("Saving player data on demand is unavailable ("
                    + ex.getClass().getSimpleName() + "); restored players are saved with the server's autosave");
            return true;
        } catch (RuntimeException ex) {
            Logger.getLogger("Arcade").warning("Could not save the data of " + player.getName() + " after restoring "
                    + "them (" + ex + "); their recovery journal is kept and applied again on their next join");
            return false;
        }
    }

    /** Whether the server is shutting down (false when the implementation cannot tell). */
    public static boolean isStopping() {
        try {
            return Bukkit.isStopping();
        } catch (RuntimeException ex) {
            Logger.getLogger("Arcade").fine("Server stop state unavailable: " + ex.getClass().getSimpleName());
            return false;
        }
    }

    /** Whether sidebars can use component score names with hidden numbers. */
    public static synchronized boolean supportsScoreFormatting() {
        if (scoreFormatting == null) {
            try {
                Scoreboard probe = Bukkit.getScoreboardManager().getNewScoreboard();
                Objective objective = probe.registerNewObjective("probe", Criteria.DUMMY, Component.empty());
                objective.numberFormat(NumberFormat.blank());
                objective.getScore("probe").customName(Component.empty());
                objective.unregister();
                scoreFormatting = true;
            } catch (RuntimeException ex) {
                Logger.getLogger("Arcade").info("Sidebar number formatting is unavailable on this server ("
                        + ex.getClass().getSimpleName() + "); using plain sidebar lines");
                scoreFormatting = false;
            }
        }
        return scoreFormatting;
    }

    /**
     * Hides an entity from everyone except players it is explicitly shown to. Returns false when
     * the server cannot hide entities per player; the entity then stays visible to all.
     */
    public static boolean hideByDefault(Entity entity) {
        if (!perPlayerVisibility) {
            return false;
        }
        try {
            entity.setVisibleByDefault(false);
            return true;
        } catch (RuntimeException ex) {
            perPlayerVisibility = false;
            Logger.getLogger("Arcade").info("Per-player entity visibility unavailable ("
                    + ex.getClass().getSimpleName() + "); arena visuals are visible to anyone nearby");
            return false;
        }
    }

    /**
     * Releases a spectator camera. Paper only allows this in spectator mode and can still report a
     * stale camera for a player who already left spectator mode (it resets once the camera entity
     * is gone), so this never throws.
     */
    public static void releaseCamera(Player player) {
        try {
            if (player.getGameMode() == GameMode.SPECTATOR && player.getSpectatorTarget() != null) {
                player.setSpectatorTarget(null);
            }
        } catch (RuntimeException ex) {
            Logger.getLogger("Arcade").fine("Camera release failed for " + player.getName() + ": " + ex);
        }
    }

    /** Sets a display billboard mode when supported. */
    public static void billboard(Display display, Display.Billboard billboard) {
        if (!billboards) {
            return;
        }
        try {
            display.setBillboard(billboard);
        } catch (RuntimeException ex) {
            billboards = false;
            Logger.getLogger("Arcade").info("Display billboards unavailable (" + ex.getClass().getSimpleName() + ")");
        }
    }

    /**
     * Whether the server has delivered every chunk within {@code radius} chunks of {@code at} to this
     * player (Paper paces chunk sending by the client's own acknowledgements). Null when the server
     * cannot tell.
     */
    public static Boolean chunksSent(Player player, Location at, int radius) {
        if (!chunkSent) {
            return null;
        }
        try {
            int cx = at.getBlockX() >> 4;
            int cz = at.getBlockZ() >> 4;
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (!player.isChunkSent(Chunk.getChunkKey(cx + dx, cz + dz))) {
                        return false;
                    }
                }
            }
            return true;
        } catch (RuntimeException | LinkageError ex) {
            chunkSent = false;
            Logger.getLogger("Arcade").info("Chunk delivery cannot be checked (" + ex.getClass().getSimpleName()
                    + "); loading falls back to timing");
            return null;
        }
    }

    /** Shows a block-breaking overlay to one player when supported (0 removes it). */
    public static void blockDamage(Player player, Location at, float progress, int sourceId) {
        if (!blockDamage) {
            return;
        }
        try {
            player.sendBlockDamage(at, progress, sourceId);
        } catch (RuntimeException ex) {
            blockDamage = false;
            Logger.getLogger("Arcade").info("Block damage overlays unavailable (" + ex.getClass().getSimpleName() + ")");
        }
    }
}
