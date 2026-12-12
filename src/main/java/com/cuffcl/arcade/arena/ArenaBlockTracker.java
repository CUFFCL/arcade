package com.cuffcl.arcade.arena;

import com.cuffcl.arcade.util.Cuboid;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Records every block a game changes so the arena can be restored exactly. Games must declare
 * the regions they may modify during preparation; those regions are journaled to disk before
 * any change so a crash can never permanently destroy the map.
 */
public final class ArenaBlockTracker {

    private final World world;
    private final String arenaId;
    private final ArenaRestoreJournal journal;
    private final List<Cuboid> protectedRegions = new ArrayList<>();
    private final Map<Long, BlockData> originals = new HashMap<>();
    private boolean journaled;
    private boolean restoring;

    public ArenaBlockTracker(World world, String arenaId, ArenaRestoreJournal journal) {
        this.world = world;
        this.arenaId = arenaId;
        this.journal = journal;
    }

    public static long pack(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }

    public static int unpackX(long packed) {
        return (int) (packed >> 38);
    }

    public static int unpackY(long packed) {
        return (int) (packed << 52 >> 52);
    }

    public static int unpackZ(long packed) {
        return (int) (packed << 26 >> 38);
    }

    /** Declares a region the game may modify. Only allowed before journaling. */
    public void protect(Cuboid region) {
        if (journaled) {
            throw new IllegalStateException("Regions must be protected during preparation");
        }
        protectedRegions.add(region);
    }

    public boolean hasProtectedRegions() {
        return !protectedRegions.isEmpty();
    }

    public List<Cuboid> protectedRegions() {
        return List.copyOf(protectedRegions);
    }

    /** Captures and journals the protected regions. Main thread for capture, IO thread for the write. */
    public CompletableFuture<Void> journal() {
        journaled = true;
        if (protectedRegions.isEmpty()) {
            return CompletableFuture.completedFuture(null);
        }
        List<ArenaRestoreJournal.RegionSnapshot> snapshots = new ArrayList<>();
        for (Cuboid region : protectedRegions) {
            ArenaRestoreJournal.RegionEncoder encoder = new ArenaRestoreJournal.RegionEncoder(region);
            for (int y = region.minY(); y <= region.maxY(); y++) {
                for (int z = region.minZ(); z <= region.maxZ(); z++) {
                    for (int x = region.minX(); x <= region.maxX(); x++) {
                        encoder.accept(world.getBlockAt(x, y, z).getBlockData().getAsString());
                    }
                }
            }
            snapshots.add(encoder.finish());
        }
        return journal.write(new ArenaRestoreJournal.Entry(arenaId, world.getName(), snapshots));
    }

    private boolean isProtected(int x, int y, int z) {
        for (Cuboid region : protectedRegions) {
            if (region.contains(x, y, z)) {
                return true;
            }
        }
        return false;
    }

    /** Changes a block inside a protected region, remembering the original. */
    public void set(int x, int y, int z, BlockData data) {
        if (!journaled || restoring) {
            throw new IllegalStateException("Arena blocks can only change while the game is running");
        }
        if (!isProtected(x, y, z)) {
            throw new IllegalArgumentException("Block " + x + "," + y + "," + z + " is outside the protected regions of "
                    + arenaId);
        }
        Block block = world.getBlockAt(x, y, z);
        originals.putIfAbsent(pack(x, y, z), block.getBlockData());
        block.setBlockData(data, false);
    }

    public void setType(int x, int y, int z, Material material) {
        set(x, y, z, material.createBlockData());
    }

    /** Restores a single block to its original state if it was changed. */
    public void restore(int x, int y, int z) {
        BlockData original = originals.remove(pack(x, y, z));
        if (original != null) {
            world.getBlockAt(x, y, z).setBlockData(original, false);
        }
    }

    /** The block data the arena had before the game touched it. */
    public BlockData original(int x, int y, int z) {
        BlockData original = originals.get(pack(x, y, z));
        return original != null ? original : world.getBlockAt(x, y, z).getBlockData();
    }

    public int modifiedCount() {
        return originals.size();
    }

    /**
     * Restores all changed blocks spread over ticks, then deletes the journal and runs
     * {@code done}. Returns the restoring task, or {@code null} if it completed immediately.
     */
    public BukkitTask restoreAll(Plugin plugin, int perTick, Runnable done) {
        restoring = true;
        if (originals.isEmpty()) {
            finishRestore(done);
            return null;
        }
        Iterator<Map.Entry<Long, BlockData>> it = new ArrayList<>(originals.entrySet()).iterator();
        originals.clear();
        BukkitTask[] holder = new BukkitTask[1];
        holder[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            int n = 0;
            while (it.hasNext() && n++ < perTick) {
                Map.Entry<Long, BlockData> e = it.next();
                long p = e.getKey();
                world.getBlockAt(unpackX(p), unpackY(p), unpackZ(p)).setBlockData(e.getValue(), false);
            }
            if (!it.hasNext()) {
                holder[0].cancel();
                finishRestore(done);
            }
        }, 1L, 1L);
        return holder[0];
    }

    /** Synchronous restore used during shutdown. */
    public void restoreAllNow() {
        restoring = true;
        for (Map.Entry<Long, BlockData> e : originals.entrySet()) {
            long p = e.getKey();
            world.getBlockAt(unpackX(p), unpackY(p), unpackZ(p)).setBlockData(e.getValue(), false);
        }
        originals.clear();
        // The journal stays: the server saves the worlds after the plugins are disabled, and a
        // journal found on the next start only puts back blocks that are already right.
    }

    private void finishRestore(Runnable done) {
        if (journaled && !protectedRegions.isEmpty()) {
            journal.deleteWhenSaved(arenaId, world.getName(), protectedRegions);
        }
        if (done != null) {
            done.run();
        }
    }
}
