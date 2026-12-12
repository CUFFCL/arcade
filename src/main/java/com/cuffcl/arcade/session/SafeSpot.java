package com.cuffcl.arcade.session;

import com.cuffcl.arcade.util.Cuboid;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;

/**
 * Keeps players out of walls: a spawn whose feet or head block is solid, or that has nothing to
 * stand on, is moved to the nearest standable spot within a few blocks (inside the arena). Used
 * after the arrival teleport, when the chunk is loaded anyway.
 */
public final class SafeSpot {

    /** Block lookups, so the search can be tested without a world. */
    public interface Blocks {
        boolean passable(int x, int y, int z);

        boolean solid(int x, int y, int z);
    }

    static final int MAX_RADIUS = 4;

    private SafeSpot() {
    }

    public static Blocks of(World world) {
        return new Blocks() {
            @Override
            public boolean passable(int x, int y, int z) {
                Material type = world.getBlockAt(x, y, z).getType();
                return !type.isSolid() && type != Material.WATER && type != Material.LAVA;
            }

            @Override
            public boolean solid(int x, int y, int z) {
                return world.getBlockAt(x, y, z).getType().isSolid();
            }
        };
    }

    static boolean standable(Blocks blocks, int x, int y, int z) {
        return blocks.passable(x, y, z) && blocks.passable(x, y + 1, z) && blocks.solid(x, y - 1, z);
    }

    /**
     * Returns {@code null} when {@code spawn} is fine, otherwise the closest standable block centre
     * (same facing) within {@link #MAX_RADIUS} blocks horizontally and one block vertically, or
     * {@code null} if there is none inside {@code bounds}.
     */
    public static Location adjust(Location spawn, Blocks blocks, Cuboid bounds) {
        int bx = spawn.getBlockX();
        int by = spawn.getBlockY();
        int bz = spawn.getBlockZ();
        if (standable(blocks, bx, by, bz)) {
            return null;
        }
        for (int r = 1; r <= MAX_RADIUS; r++) {
            Location best = null;
            double bestDist = Double.MAX_VALUE;
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
                        continue;
                    }
                    for (int dy : new int[] {0, 1, -1}) {
                        int x = bx + dx;
                        int y = by + dy;
                        int z = bz + dz;
                        if (bounds != null && bounds.horizontalInset(x + 0.5, z + 0.5) < 1.0) {
                            continue;
                        }
                        if (!standable(blocks, x, y, z)) {
                            continue;
                        }
                        double d = dx * dx + dz * dz + dy * dy * 0.5;
                        if (d < bestDist) {
                            bestDist = d;
                            best = new Location(spawn.getWorld(), x + 0.5, y, z + 0.5, spawn.getYaw(), spawn.getPitch());
                        }
                    }
                }
            }
            if (best != null) {
                return best;
            }
        }
        return null;
    }
}
