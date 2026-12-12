package com.cuffcl.arcade.arena;

import com.cuffcl.arcade.util.Cuboid;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * Crash journal for arenas whose blocks a game modifies. Before the first block change the
 * original blocks of every protected region are written to disk; if the server stops before the
 * arena was restored, the journal is replayed on the next start.
 */
public final class ArenaRestoreJournal {

    /** Original blocks of one region, palette encoded and run-length compressed. */
    public record RegionSnapshot(Cuboid region, List<String> palette, int[] runs) {
        /** Iterates blocks in y, z, x order calling the consumer with palette entries. */
        public void forEach(BlockVisitor visitor) {
            int x = region.minX();
            int y = region.minY();
            int z = region.minZ();
            for (int i = 0; i + 1 < runs.length; i += 2) {
                int count = runs[i];
                String data = palette.get(runs[i + 1]);
                for (int c = 0; c < count; c++) {
                    visitor.visit(x, y, z, data);
                    x++;
                    if (x > region.maxX()) {
                        x = region.minX();
                        z++;
                        if (z > region.maxZ()) {
                            z = region.minZ();
                            y++;
                        }
                    }
                }
            }
        }
    }

    @FunctionalInterface
    public interface BlockVisitor {
        void visit(int x, int y, int z, String blockData);
    }

    /** Incrementally builds a {@link RegionSnapshot} while scanning blocks in y, z, x order. */
    public static final class RegionEncoder {
        private final Cuboid region;
        private final List<String> palette = new ArrayList<>();
        private final Map<String, Integer> paletteIndex = new HashMap<>();
        private final List<Integer> runs = new ArrayList<>();
        private int currentIndex = -1;
        private int currentCount;

        public RegionEncoder(Cuboid region) {
            this.region = region;
        }

        public void accept(String blockData) {
            int index = paletteIndex.computeIfAbsent(blockData, k -> {
                palette.add(k);
                return palette.size() - 1;
            });
            if (index == currentIndex) {
                currentCount++;
            } else {
                flush();
                currentIndex = index;
                currentCount = 1;
            }
        }

        private void flush() {
            if (currentCount > 0) {
                runs.add(currentCount);
                runs.add(currentIndex);
            }
        }

        public RegionSnapshot finish() {
            flush();
            currentCount = 0;
            int[] array = runs.stream().mapToInt(Integer::intValue).toArray();
            return new RegionSnapshot(region, List.copyOf(palette), array);
        }
    }

    public record Entry(String arenaId, String worldName, List<RegionSnapshot> regions) { }

    /** Ticks to wait after the restored blocks were handed to the chunk saver before deleting. */
    static final long SAVE_MARGIN_TICKS = 100;

    /** A journal waiting for its restored blocks to reach the disk. Main thread only. */
    private static final class PendingDelete {
        final String worldName;
        final List<int[]> chunks;
        long savedAt = -1;

        PendingDelete(String worldName, List<int[]> chunks) {
            this.worldName = worldName;
            this.chunks = chunks;
        }
    }

    private final Path directory;
    private final Executor io;
    private final Logger logger;
    private final Map<String, PendingDelete> pendingDeletes = new HashMap<>();
    private long ticks;

    public ArenaRestoreJournal(Path directory, Executor io, Logger logger) {
        this.directory = directory;
        this.io = io;
        this.logger = logger;
    }

    private Path fileFor(String arenaId) {
        return directory.resolve(arenaId + ".blocks.yml");
    }

    public CompletableFuture<Void> write(Entry entry) {
        // a new journal replaces the file; an older pending delete must not remove it
        pendingDeletes.remove(entry.arenaId());
        String document = encode(entry);
        return CompletableFuture.runAsync(() -> {
            try {
                Files.createDirectories(directory);
                Path target = fileFor(entry.arenaId());
                Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
                Files.writeString(tmp, document, StandardCharsets.UTF_8);
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException ex) {
                throw new UncheckedIOException("Failed to write arena restore journal for " + entry.arenaId(), ex);
            }
        }, io);
    }

    /**
     * Deletes the journal once the restored blocks are on disk. Restoring only changes blocks in
     * memory; deleting the journal right away would leave a damaged arena and no journal after a
     * crash before the next chunk save. Paper writes chunks when they unload and on world saves,
     * so the file goes once the arena's chunks are unloaded or its world was saved, plus a margin
     * for the asynchronous write. A crash before that replays the journal, which only puts back
     * blocks that are already right. Call on the main thread.
     */
    public void deleteWhenSaved(String arenaId, String worldName, Collection<Cuboid> regions) {
        List<int[]> chunks = new ArrayList<>();
        for (Cuboid c : regions) {
            for (int cx = c.minX() >> 4; cx <= c.maxX() >> 4; cx++) {
                for (int cz = c.minZ() >> 4; cz <= c.maxZ() >> 4; cz++) {
                    chunks.add(new int[] {cx, cz});
                }
            }
        }
        pendingDeletes.put(arenaId, new PendingDelete(worldName, chunks));
    }

    /** Whether a restored arena's journal is still waiting for its blocks to be saved. */
    public boolean deletePending(String arenaId) {
        return pendingDeletes.containsKey(arenaId);
    }

    /** A world was saved; its pending journals can go after the margin. Main thread. */
    public void worldSaved(String worldName) {
        for (PendingDelete p : pendingDeletes.values()) {
            if (p.worldName.equals(worldName) && p.savedAt < 0) {
                p.savedAt = ticks;
            }
        }
    }

    /** Advances the pending deletions by {@code elapsed} ticks. Main thread. */
    public void tick(long elapsed) {
        ticks += elapsed;
        Iterator<Map.Entry<String, PendingDelete>> it = pendingDeletes.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, PendingDelete> e = it.next();
            PendingDelete p = e.getValue();
            if (p.savedAt < 0) {
                World world = Bukkit.getWorld(p.worldName);
                if (world == null || p.chunks.stream().noneMatch(c -> world.isChunkLoaded(c[0], c[1]))) {
                    p.savedAt = ticks;
                }
            }
            if (p.savedAt >= 0 && ticks - p.savedAt >= SAVE_MARGIN_TICKS) {
                it.remove();
                delete(e.getKey());
            }
        }
    }

    public CompletableFuture<Void> delete(String arenaId) {
        return CompletableFuture.runAsync(() -> deleteNow(arenaId), io);
    }

    public void deleteNow(String arenaId) {
        try {
            Files.deleteIfExists(fileFor(arenaId));
        } catch (IOException ex) {
            logger.log(Level.WARNING, "Could not delete arena restore journal for " + arenaId, ex);
        }
    }

    /** Loads every pending journal entry. */
    public CompletableFuture<List<Entry>> loadAll() {
        return CompletableFuture.supplyAsync(() -> {
            List<Entry> out = new ArrayList<>();
            if (!Files.isDirectory(directory)) {
                return out;
            }
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(directory, "*.blocks.yml")) {
                for (Path file : stream) {
                    try {
                        out.add(decode(Files.readString(file, StandardCharsets.UTF_8)));
                    } catch (RuntimeException ex) {
                        logger.log(Level.SEVERE, "Unreadable arena restore journal " + file, ex);
                    }
                }
            } catch (IOException ex) {
                throw new UncheckedIOException(ex);
            }
            return out;
        }, io);
    }

    static String encode(Entry entry) {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("arena", entry.arenaId());
        yaml.set("world", entry.worldName());
        List<Map<String, Object>> regions = new ArrayList<>();
        for (RegionSnapshot r : entry.regions()) {
            Cuboid c = r.region();
            ByteBuffer buffer = ByteBuffer.allocate(r.runs().length * 4);
            for (int v : r.runs()) {
                buffer.putInt(v);
            }
            regions.add(Map.of(
                    "bounds", c.minX() + "," + c.minY() + "," + c.minZ() + "," + c.maxX() + "," + c.maxY() + "," + c.maxZ(),
                    "palette", r.palette(),
                    "runs", Base64.getEncoder().encodeToString(buffer.array())));
        }
        yaml.set("regions", regions);
        return yaml.saveToString();
    }

    static Entry decode(String text) {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(text);
        } catch (InvalidConfigurationException ex) {
            throw new IllegalArgumentException("Corrupt arena journal", ex);
        }
        List<RegionSnapshot> regions = new ArrayList<>();
        for (Map<?, ?> m : yaml.getMapList("regions")) {
            String[] b = String.valueOf(m.get("bounds")).split(",");
            Cuboid c = new Cuboid(Integer.parseInt(b[0]), Integer.parseInt(b[1]), Integer.parseInt(b[2]),
                    Integer.parseInt(b[3]), Integer.parseInt(b[4]), Integer.parseInt(b[5]));
            List<String> palette = new ArrayList<>();
            if (m.get("palette") instanceof List<?> list) {
                for (Object o : list) {
                    palette.add(String.valueOf(o));
                }
            }
            byte[] raw = Base64.getDecoder().decode(String.valueOf(m.get("runs")));
            ByteBuffer buffer = ByteBuffer.wrap(raw);
            int[] runs = new int[raw.length / 4];
            for (int i = 0; i < runs.length; i++) {
                runs[i] = buffer.getInt();
            }
            regions.add(new RegionSnapshot(c, palette, runs));
        }
        return new Entry(yaml.getString("arena", "unknown"), yaml.getString("world", "world"), regions);
    }
}
