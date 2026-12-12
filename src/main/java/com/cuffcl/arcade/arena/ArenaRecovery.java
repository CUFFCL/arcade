package com.cuffcl.arcade.arena;

import com.cuffcl.arcade.util.Cuboid;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.event.world.WorldSaveEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Replays arena block journals left behind by a crash, restoring every changed block spread over
 * several ticks. The arena stays locked until its restoration finished. When the arena's world is
 * loaded later by another plugin (Multiverse and similar), the journal is replayed as soon as that
 * world loads; the arena cannot be used before.
 */
public final class ArenaRecovery implements Listener {

    private static final int BLOCKS_PER_TICK = 4000;

    private final Plugin plugin;
    private final ArenaManager arenas;
    private final ArenaRestoreJournal journal;
    private final Logger logger;
    private final Map<String, List<ArenaRestoreJournal.Entry>> waitingForWorld = new HashMap<>();

    public ArenaRecovery(Plugin plugin, ArenaManager arenas, ArenaRestoreJournal journal) {
        this.plugin = plugin;
        this.arenas = arenas;
        this.journal = journal;
        this.logger = plugin.getLogger();
    }

    /** Drives the journal deletions that wait for restored blocks to be saved. */
    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> journal.tick(20), 20L, 20L);
    }

    @EventHandler
    public void onWorldSave(WorldSaveEvent event) {
        journal.worldSaved(event.getWorld().getName());
    }

    public void recoverPending() {
        journal.loadAll().whenComplete((entries, ex) -> {
            if (ex != null) {
                logger.log(Level.SEVERE, "Could not read arena restore journals", ex);
                return;
            }
            if (!entries.isEmpty()) {
                Bukkit.getScheduler().runTask(plugin, () -> entries.forEach(this::restore));
            }
        });
    }

    /** Worlds loaded after startup (world manager plugins) get their pending arena restores now. */
    @EventHandler
    public void onWorldLoad(WorldLoadEvent event) {
        List<ArenaRestoreJournal.Entry> pending = waitingForWorld.remove(event.getWorld().getName());
        if (pending != null) {
            pending.forEach(this::restore);
        }
    }

    /** Number of arena journals waiting for their world to load. */
    public int waitingCount() {
        return waitingForWorld.values().stream().mapToInt(List::size).sum();
    }

    private record Change(int x, int y, int z, String data) { }

    private void restore(ArenaRestoreJournal.Entry entry) {
        World world = Bukkit.getWorld(entry.worldName());
        arenas.lock(entry.arenaId());
        if (world == null) {
            waitingForWorld.computeIfAbsent(entry.worldName(), k -> new ArrayList<>()).add(entry);
            logger.warning("Arena '" + entry.arenaId() + "' has an unfinished restore journal; it stays locked and is"
                    + " restored as soon as world '" + entry.worldName() + "' is loaded");
            return;
        }
        List<Change> changes = new ArrayList<>();
        for (ArenaRestoreJournal.RegionSnapshot region : entry.regions()) {
            region.forEach((x, y, z, data) -> changes.add(new Change(x, y, z, data)));
        }
        logger.info("Checking arena '" + entry.arenaId() + "' against its restore journal (" + changes.size()
                + " blocks)");
        int[] index = {0};
        int[] restored = {0};
        BukkitTask[] task = new BukkitTask[1];
        task[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            int end = Math.min(changes.size(), index[0] + BLOCKS_PER_TICK);
            for (; index[0] < end; index[0]++) {
                Change c = changes.get(index[0]);
                Block block = world.getBlockAt(c.x(), c.y(), c.z());
                if (!block.getBlockData().getAsString().equals(c.data())) {
                    try {
                        BlockData data = Bukkit.createBlockData(c.data());
                        block.setBlockData(data, false);
                        restored[0]++;
                    } catch (IllegalArgumentException ex) {
                        logger.warning("Unknown block data '" + c.data() + "' in journal of " + entry.arenaId());
                    }
                }
            }
            if (index[0] >= changes.size()) {
                task[0].cancel();
                List<Cuboid> regions = new ArrayList<>();
                entry.regions().forEach(r -> regions.add(r.region()));
                journal.deleteWhenSaved(entry.arenaId(), entry.worldName(), regions);
                arenas.release(entry.arenaId());
                logger.info(restored[0] == 0 ? "Arena '" + entry.arenaId() + "' was intact"
                        : "Arena '" + entry.arenaId() + "' restored (" + restored[0] + " blocks changed back)");
            }
        }, 1L, 1L);
    }
}
