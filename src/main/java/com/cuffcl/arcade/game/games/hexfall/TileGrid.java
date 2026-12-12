package com.cuffcl.arcade.game.games.hexfall;

import com.cuffcl.arcade.arena.ArenaBlockTracker;
import com.cuffcl.arcade.util.Cuboid;
import com.cuffcl.arcade.util.MathUtil;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Pure Hexfall floor model. Each block of every layer region is a tile that goes
 * SOLID -> CRACKED -> GONE. Cracked tiles are kept in insertion order so advancing is cheap.
 */
public final class TileGrid {

    public enum State { SOLID, CRACKED, GONE }

    /** A tile position (block coordinates). */
    public record Pos(int x, int y, int z) { }

    private final List<Cuboid> layers;
    private final Map<Long, State> states = new HashMap<>();
    private final LinkedHashMap<Long, Long> cracked = new LinkedHashMap<>();
    private final int[] remainingPerLayer;
    private final long[] keys;

    public TileGrid(List<Cuboid> layerRegions) {
        List<Cuboid> sorted = new ArrayList<>(layerRegions);
        sorted.sort(Comparator.comparingInt(Cuboid::maxY).reversed());
        this.layers = List.copyOf(sorted);
        this.remainingPerLayer = new int[layers.size()];
        for (int i = 0; i < layers.size(); i++) {
            Cuboid c = layers.get(i);
            for (int y = c.minY(); y <= c.maxY(); y++) {
                for (int z = c.minZ(); z <= c.maxZ(); z++) {
                    for (int x = c.minX(); x <= c.maxX(); x++) {
                        if (states.put(ArenaBlockTracker.pack(x, y, z), State.SOLID) == null) {
                            remainingPerLayer[i]++;
                        }
                    }
                }
            }
        }
        this.keys = states.keySet().stream().mapToLong(Long::longValue).toArray();
    }

    /** Layers sorted from top to bottom. */
    public List<Cuboid> layers() {
        return layers;
    }

    public boolean isTile(int x, int y, int z) {
        return states.containsKey(ArenaBlockTracker.pack(x, y, z));
    }

    public State state(int x, int y, int z) {
        return states.get(ArenaBlockTracker.pack(x, y, z));
    }

    /** Starts cracking a solid tile. Returns true if it changed. */
    public boolean crack(int x, int y, int z, long now) {
        long key = ArenaBlockTracker.pack(x, y, z);
        if (states.get(key) != State.SOLID) {
            return false;
        }
        states.put(key, State.CRACKED);
        cracked.put(key, now);
        return true;
    }

    /** Tiles that have been cracked for at least {@code delay} ticks become GONE. */
    public List<Pos> advance(long now, int delay) {
        List<Pos> gone = new ArrayList<>();
        Iterator<Map.Entry<Long, Long>> it = cracked.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Long, Long> e = it.next();
            if (now - e.getValue() < delay) {
                break;
            }
            it.remove();
            long key = e.getKey();
            states.put(key, State.GONE);
            Pos pos = unpack(key);
            int layer = layerOf(pos.y());
            if (layer >= 0) {
                remainingPerLayer[layer]--;
            }
            gone.add(pos);
        }
        return gone;
    }

    /** Turns a GONE tile back into SOLID (restore power-up). Returns true when it changed. */
    public boolean restore(int x, int y, int z) {
        long key = ArenaBlockTracker.pack(x, y, z);
        if (states.get(key) != State.GONE) {
            return false;
        }
        states.put(key, State.SOLID);
        int layer = layerOf(y);
        if (layer >= 0) {
            remainingPerLayer[layer]++;
        }
        return true;
    }

    public int layerOf(int y) {
        for (int i = 0; i < layers.size(); i++) {
            Cuboid c = layers.get(i);
            if (y >= c.minY() && y <= c.maxY()) {
                return i;
            }
        }
        return -1;
    }

    public int remaining(int layer) {
        return remainingPerLayer[layer];
    }

    public int crackedCount() {
        return cracked.size();
    }

    /** Lowest Y of the bottom layer. */
    public int bottomY() {
        int min = Integer.MAX_VALUE;
        for (Cuboid c : layers) {
            min = Math.min(min, c.minY());
        }
        return min;
    }

    /** Random solid tiles, used by the meltdown. */
    public List<Pos> randomSolid(int count, Random random) {
        List<Pos> out = new ArrayList<>();
        if (count <= 0 || states.isEmpty()) {
            return out;
        }
        for (int i = 0; i < count * 4 && out.size() < count; i++) {
            long key = keys[random.nextInt(keys.length)];
            if (states.get(key) == State.SOLID) {
                out.add(unpack(key));
            }
        }
        return out;
    }

    /** Crack delay shrinking linearly over the ramp; fixed during the meltdown. */
    public static int crackDelay(long gameTicks, boolean meltdown, HexfallTuning t) {
        if (meltdown) {
            return t.meltdownCrackDelayTicks();
        }
        double progress = MathUtil.clamp(gameTicks / (t.crackDelayRampSeconds() * 20.0), 0, 1);
        return (int) Math.round(MathUtil.lerp(t.crackDelayStartTicks(), t.crackDelayMinTicks(), progress));
    }

    private static Pos unpack(long key) {
        int x = (int) (key >> 38);
        int y = (int) (key << 52 >> 52);
        int z = (int) (key << 26 >> 38);
        return new Pos(x, y, z);
    }
}
