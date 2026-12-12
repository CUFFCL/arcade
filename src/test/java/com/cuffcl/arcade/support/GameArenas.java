package com.cuffcl.arcade.support;

import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.arena.ArenaDraft;
import com.cuffcl.arcade.arena.ArenaPoint;
import com.cuffcl.arcade.game.ColorZone;
import com.cuffcl.arcade.util.Cuboid;
import org.bukkit.Material;
import org.bukkit.World;

/** Builds a small, valid arena for any built-in game in a mocked world. */
public final class GameArenas {

    public static final int RADIUS = 14;

    private GameArenas() {
    }

    public static Arena build(String gameId, World world, int cx, int cy, int cz) {
        ArcadeTestBase.floor(world, cx, cy - 1, cz, RADIUS);
        ArenaDraft d = new ArenaDraft(gameId + "_test", gameId);
        d.worldName(world.getName());
        d.center(new ArenaPoint(cx + 0.5, cy, cz + 0.5, 0, 0));
        d.bounds(new Cuboid(cx - RADIUS, cy - 10, cz - RADIUS, cx + RADIUS, cy + 20, cz + RADIUS));
        d.spectator(new ArenaPoint(cx + 0.5, cy + 8, cz + 0.5, 0, 0));
        d.enabled(true);
        switch (gameId) {
            case "pulse_tiles", "simon_says" -> {
                tiles(d, world, ColorZone.RED, cx + 2, cy - 1, cz + 2);
                tiles(d, world, ColorZone.BLUE, cx - 6, cy - 1, cz + 2);
                tiles(d, world, ColorZone.GREEN, cx + 2, cy - 1, cz - 6);
                tiles(d, world, ColorZone.YELLOW, cx - 6, cy - 1, cz - 6);
                if (gameId.equals("simon_says")) {
                    d.options().put("circle-radius", 3.0);
                }
            }
            case "hexfall" -> {
                d.regions("layers").add(new Cuboid(cx - 8, cy - 1, cz - 8, cx + 8, cy - 1, cz + 8));
                for (int x = cx - 8; x <= cx + 8; x++) {
                    for (int z = cz - 8; z <= cz + 8; z++) {
                        world.getBlockAt(x, cy - 6, z).setType(Material.SANDSTONE);
                    }
                }
                d.regions("layers").add(new Cuboid(cx - 8, cy - 6, cz - 8, cx + 8, cy - 6, cz + 8));
            }
            case "beacon_blitz" -> {
                d.points("beacons").add(new ArenaPoint(cx + 6.5, cy, cz + 0.5, 0, 0));
                d.points("beacons").add(new ArenaPoint(cx - 5.5, cy, cz + 0.5, 0, 0));
                d.points("beacons").add(new ArenaPoint(cx + 0.5, cy, cz + 6.5, 0, 0));
            }
            case "void_gaze" -> d.points("eye").add(new ArenaPoint(cx + 0.5, cy + 9, cz + 0.5, 0, 0));
            case "rift_run" -> {
                d.points("rifts").add(new ArenaPoint(cx + 6.5, cy, cz + 6.5, 0, 0));
                d.points("rifts").add(new ArenaPoint(cx - 5.5, cy, cz + 6.5, 0, 0));
                d.points("rifts").add(new ArenaPoint(cx + 6.5, cy, cz - 5.5, 0, 0));
                d.points("rifts").add(new ArenaPoint(cx - 5.5, cy, cz - 5.5, 0, 0));
                d.points("rifts").add(new ArenaPoint(cx + 0.5, cy, cz + 9.5, 0, 0));
            }
            default -> {
                // Hot Potato, Balley, Core Collapse, Meteor Panic and Time Bomb only need the base data.
            }
        }
        return d.build().orElseThrow();
    }

    private static void tiles(ArenaDraft d, World world, ColorZone color, int x, int y, int z) {
        Cuboid tile = new Cuboid(x, y, z, x + 4, y, z + 4);
        for (int bx = tile.minX(); bx <= tile.maxX(); bx++) {
            for (int bz = tile.minZ(); bz <= tile.maxZ(); bz++) {
                world.getBlockAt(bx, y, bz).setType(color.solid());
            }
        }
        d.regions(color.tileKey()).add(tile);
    }
}
