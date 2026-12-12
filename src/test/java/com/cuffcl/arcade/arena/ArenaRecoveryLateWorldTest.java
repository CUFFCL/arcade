package com.cuffcl.arcade.arena;

import com.cuffcl.arcade.support.ArcadeTestBase;
import com.cuffcl.arcade.util.Cuboid;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.Logger;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.event.world.WorldSaveEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Seen on a live server: after a crash the arena world was loaded by another plugin one tick after
 * the arcade started, and the arena's block journal was skipped while the arena was listed as ready.
 */
class ArenaRecoveryLateWorldTest extends ArcadeTestBase {

    @TempDir
    Path dir;

    @Test
    void arenaStaysLockedUntilItsWorldLoadsThenIsRestored() throws Exception {
        Cuboid region = new Cuboid(0, 64, 0, 1, 64, 1);
        ArenaRestoreJournal.RegionEncoder encoder = new ArenaRestoreJournal.RegionEncoder(region);
        for (int i = 0; i < 4; i++) {
            encoder.accept("minecraft:stone");
        }
        ArenaRestoreJournal journal = new ArenaRestoreJournal(dir, Runnable::run, Logger.getLogger("test"));
        journal.write(new ArenaRestoreJournal.Entry("late_arena", "lateworld", List.of(encoder.finish()))).join();
        assertTrue(Files.list(dir).findAny().isPresent(), "journal on disk");

        ArenaRecovery recovery = new ArenaRecovery(plugin, core.arenas(), journal);
        server.getPluginManager().registerEvents(recovery, plugin);
        recovery.start();
        recovery.recoverPending();
        waitUntil(() -> core.arenas().isInUse("late_arena"), 40);
        assertEquals(1, recovery.waitingCount(), "waiting for its world");

        World late = server.addSimpleWorld("lateworld");
        late.getBlockAt(0, 64, 0).setType(Material.AIR);
        late.getBlockAt(1, 64, 1).setType(Material.DIRT);
        late.loadChunk(0, 0);
        assertTrue(late.isChunkLoaded(0, 0));
        server.getPluginManager().callEvent(new WorldLoadEvent(late));
        waitUntil(() -> !core.arenas().isInUse("late_arena"), 40);

        assertEquals(Material.STONE, late.getBlockAt(0, 64, 0).getType());
        assertEquals(Material.STONE, late.getBlockAt(1, 64, 1).getType());
        assertEquals(0, recovery.waitingCount());
        // the restored blocks are only in memory until the world is saved: the journal must stay
        server.getScheduler().performTicks(200);
        assertTrue(journal.deletePending("late_arena"));
        try (var files = Files.list(dir)) {
            assertTrue(files.findAny().isPresent(), "journal kept until the restored blocks are saved");
        }
        server.getPluginManager().callEvent(new WorldSaveEvent(late));
        waitUntil(() -> {
            try (var files = Files.list(dir)) {
                return files.findAny().isEmpty();
            } catch (IOException ex) {
                return false;
            }
        }, 400);
        assertFalse(journal.deletePending("late_arena"));
        assertFalse(core.arenas().isInUse("late_arena"), "unlocked once restored");
    }
}
