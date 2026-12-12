package com.cuffcl.arcade.game.games.hexfall;

import com.cuffcl.arcade.animation.Transforms;
import com.cuffcl.arcade.cinematic.Actor;
import com.cuffcl.arcade.cinematic.CinematicScript;
import com.cuffcl.arcade.cinematic.Scene;
import com.cuffcl.arcade.game.GameContext;
import com.cuffcl.arcade.util.Cuboid;
import com.cuffcl.arcade.util.Vec3;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Hexfall intro: a player walks across the top floor and every tile behind them cracks, flashes,
 * fades and drops (client-side block changes only; the real floor is untouched); they jump over a gap to a
 * safe tile. A second player stands still: their tile goes the same way and they drop to the layer
 * below. Low camera at floor level, then down through the gap.
 */
final class HexfallIntro {

    private HexfallIntro() {
    }

    static CinematicScript script(GameContext ctx, HexfallGame game) {
        Scene scene = new Scene(ctx);
        Cuboid top = game.grid.layers().isEmpty() ? null : game.grid.layers().get(0);
        double floorY = top == null ? ctx.center().getY() : top.maxY() + 1;
        Vec3 c = new Vec3(ctx.center().getX(), floorY, ctx.center().getZ());
        Vec3 start = c.add(-4, 0, 0);
        Vec3 jumpFrom = c.add(1, 0, 0);
        Vec3 landing = c.add(4, 0, 0);
        Vec3 still = c.add(0, 0, 4);
        Actor[] actors = new Actor[2];

        scene.camera(0, c.add(-2, 2.5, -6), c.add(0, 0.5, 0))
                .camera(90, c.add(2, 2.2, -6), c.add(1, 0.5, 0));
        scene.cue(0, stage -> {
            actors[0] = Actor.spawn(stage, scene.loc(start), Component.text("Player"));
            actors[1] = Actor.spawn(stage, scene.loc(still), Component.text("Player"));
            actors[1].face(scene.loc(c));
        });
        scene.caption(4, "intro-1", 40);
        scene.cue(10, stage -> actors[0].moveTo(scene.loc(jumpFrom), 40));
        // tiles under the walker crack and fall a moment later
        for (int i = 0; i <= 5; i++) {
            Vec3 tile = start.add(i, -1, 0);
            int crackAt = 10 + i * 8;
            crackSequence(scene, ctx, game, tile, crackAt, 22);
        }
        scene.cue(52, stage -> actors[0].jumpTo(scene.loc(landing), 1.3, 12));
        scene.cue(54, stage -> ctx.sounds().playAt(stage.audience(), "hex.double_jump", actors[0].location()));
        scene.caption(50, "intro-2", 40);

        // the one who stands still: their tile goes the same way and they drop on the very tick it is gone
        scene.cut(96, still.add(4, 2, 3), still.add(0, 0.2, 0));
        crackSequence(scene, ctx, game, still.add(0, -1, 0), 98, 26);
        scene.caption(98, "intro-3", 44);
        double drop = game.grid.layers().size() > 1 ? floorY - (game.grid.layers().get(1).maxY() + 1) : 5;
        // free fall: about 12 ticks for 6-7 blocks, accelerating
        int fallTicks = (int) Math.max(8, Math.round(Math.sqrt(drop / 0.04)));
        scene.cue(98 + 26, stage -> actors[1].fallTo(scene.loc(still.add(0, -drop, 0)), fallTicks));
        // a cut to under the floor as the tile goes, looking up at the player dropping through the hole: a camera
        // that moved down instead passed through the solid floor beside it
        scene.cut(98 + 26, still.add(3.5, -2.2, 4.5), still.add(0, -1.5, 0));
        scene.camera(98 + 26 + fallTicks + 6, still.add(3, 1 - drop, 4), still.add(0, -drop + 0.8, 0));
        scene.cue(98 + 26 + fallTicks, stage -> ctx.sounds().playAt(stage.audience(), "hex.break", actors[1].location()));
        return scene.finish(98 + 26 + fallTicks + 14);
    }

    /**
     * One tile going CRACK, FLASH, FADE and DROP over {@code delay} ticks from {@code at}, the way the
     * game shows it: the cracked block, a white flash, see-through red glass, then nothing, with the
     * tile falling away as a display. Shown to the audience as client-side block changes only (the real
     * floor is never touched, and the cinematic shows the real blocks again when it ends). No crack
     * overlay: a block-damage overlay cannot be taken off again and would linger on the real tile.
     */
    private static void crackSequence(Scene scene, GameContext ctx, HexfallGame game, Vec3 tile, int at, int delay) {
        Location loc = scene.loc(tile.add(0.5, 0, 0.5));
        Block block = ctx.world().getBlockAt(loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
        Location where = block.getLocation();
        Location centre = new Location(ctx.world(), block.getX() + 0.5, block.getY(), block.getZ() + 0.5);
        Material cracked = game.tuning.crackedMaterial();
        scene.cue(at, stage -> {
            stage.fakeBlock(where, cracked.createBlockData());
            ctx.fx().important(Particle.BLOCK_CRUMBLE, centre.clone().add(0, 1.05, 0), 3, 0.3, 0, cracked.createBlockData());
            ctx.sounds().playAt(stage.audience(), "hex.crack", centre);
        });
        int flash = at + Math.round(delay * 0.4f);
        scene.cue(flash, stage -> stage.fakeBlock(where, Material.WHITE_CONCRETE.createBlockData()));
        scene.cue(flash + 2, stage -> stage.fakeBlock(where, cracked.createBlockData()));
        scene.cue(at + Math.round(delay * 0.7f), stage -> {
            stage.fakeBlock(where, Material.RED_STAINED_GLASS.createBlockData());
            ctx.sounds().playAt(stage.audience(), "hex.fade", centre);
        });
        scene.cue(at + delay, stage -> {
            stage.fakeBlock(where, Material.AIR.createBlockData());
            BlockDisplay falling = stage.scene(ctx.entities().block(centre, Material.RED_STAINED_GLASS.createBlockData(),
                    Transforms.box(1f, 1f, 1f), d -> d.setBrightness(new Display.Brightness(13, 13))));
            if (falling != null) {
                ctx.tasks().later(1, () -> {
                    if (falling.isValid()) {
                        Transforms.animate(falling, new Transformation(new Vector3f(-0.15f, -3f, -0.15f),
                                new Quaternionf(), new Vector3f(0.3f, 0.3f, 0.3f), new Quaternionf()), 10);
                    }
                });
            }
            ctx.sounds().playAt(stage.audience(), "hex.break", centre);
        });
    }
}
