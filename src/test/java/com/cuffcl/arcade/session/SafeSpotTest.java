package com.cuffcl.arcade.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.cuffcl.arcade.util.Cuboid;
import java.util.HashSet;
import java.util.Set;
import org.bukkit.Location;
import org.junit.jupiter.api.Test;

/** Spawns inside walls (seen on a live server with cover walls on the default spawn ring) are moved. */
class SafeSpotTest {

    /** A flat floor at y = 64 with a set of solid blocks above it. */
    private static final class Grid implements SafeSpot.Blocks {
        final Set<String> solid = new HashSet<>();

        Grid wall(int x, int y, int z) {
            solid.add(x + "," + y + "," + z);
            return this;
        }

        @Override
        public boolean passable(int x, int y, int z) {
            return !solid(x, y, z);
        }

        @Override
        public boolean solid(int x, int y, int z) {
            return y == 64 || solid.contains(x + "," + y + "," + z);
        }
    }

    private static final Cuboid ARENA = new Cuboid(-20, 60, -20, 20, 90, 20);

    @Test
    void freeSpawnIsLeftAlone() {
        assertNull(SafeSpot.adjust(new Location(null, 3.5, 65, 3.5, 90, 0), new Grid(), ARENA));
    }

    @Test
    void spawnInsideAWallMovesToTheNearestFreeBlock() {
        Grid g = new Grid();
        for (int z = -1; z <= 1; z++) {
            for (int y = 65; y <= 67; y++) {
                g.wall(6, y, z);
            }
        }
        Location moved = SafeSpot.adjust(new Location(null, 6.5, 65, 0.5, 270, 0), g, ARENA);
        assertNotNull(moved);
        assertEquals(65, moved.getBlockY());
        assertEquals(1, Math.max(Math.abs(moved.getBlockX() - 6), Math.abs(moved.getBlockZ())), "one block away");
        assertEquals(270f, moved.getYaw(), "keeps facing");
    }

    @Test
    void lowCeilingCountsAsBlocked() {
        Grid g = new Grid().wall(2, 66, 2);
        assertNotNull(SafeSpot.adjust(new Location(null, 2.5, 65, 2.5), g, ARENA), "head would be inside a block");
    }

    @Test
    void neverMovesOutsideTheArenaAndGivesUpWhenEnclosed() {
        Grid g = new Grid();
        for (int x = 14; x <= 20; x++) {
            for (int z = -20; z <= 20; z++) {
                g.wall(x, 65, z);
                g.wall(x, 66, z);
            }
        }
        Location moved = SafeSpot.adjust(new Location(null, 19.5, 65, 0.5), g, ARENA);
        assertNull(moved, "no free block within reach inside the arena");
    }
}
