package com.cuffcl.arcade.game.games.pulsetiles;

import com.cuffcl.arcade.animation.Transforms;
import com.cuffcl.arcade.cinematic.Actor;
import com.cuffcl.arcade.cinematic.CinematicScript;
import com.cuffcl.arcade.cinematic.IntroKit;
import com.cuffcl.arcade.cinematic.Scene;
import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.game.ColorZone;
import com.cuffcl.arcade.game.GameContext;
import com.cuffcl.arcade.session.SessionHud;
import com.cuffcl.arcade.util.Cuboid;
import com.cuffcl.arcade.util.Vec3;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.inventory.ItemStack;

/**
 * Pulse Tiles intro (about 9.5 s): a high, near top-down view of the colour grid; a colour is
 * called (title) and its tiles pulse; one player walks onto a lit tile, the other stays on another
 * colour; the other colours drop and take that player with them; then a low shot of the PUSH item
 * knocking a rival off a tile. Graphic, top-down language that matches the grid.
 */
final class PulseTilesIntro {

    private PulseTilesIntro() {
    }

    static CinematicScript script(GameContext ctx, PulseTilesGame game) {
        Scene scene = new Scene(ctx);
        ColorZone target = game.available.isEmpty() ? ColorZone.RED : game.available.get(0);
        ColorZone other = game.available.size() > 1 ? game.available.get(1) : target;
        Vec3 safe = tileCentre(game.tiles, target, scene.at(2, 0, 0));
        Vec3 unsafe = tileCentre(game.tiles, other, scene.at(-2, 0, 0));
        Vec3 mid = safe.add(unsafe).multiply(0.5);
        Actor[] actors = new Actor[2];
        List<BlockDisplay> overlays = new ArrayList<>();
        int called = 38;
        int drop = 76;
        int push = 116;

        scene.camera(0, mid.add(0.2, 13, 4.5), mid)
                .camera(drop, mid.add(0.2, 10.5, 4.0), mid)
                .camera(drop + 20, safe.add(3.5, 3.2, 5.0), safe.add(0, 1, 0))
                .camera(push + 38, safe.add(4.0, 2.6, 4.2), safe.add(1.5, 1, 0));
        scene.cue(0, stage -> {
            actors[0] = Actor.spawn(stage, scene.loc(unsafe.add(1.2, 0, 0.6)), Component.text("Player"));
            actors[1] = Actor.spawn(stage, scene.loc(unsafe.add(-0.6, 0, -0.6)), Component.text("Player"));
            game.cycleLabels(true);
        });
        scene.caption(4, "intro-1", 34);
        scene.cue(called, stage -> {
            SessionHud.title(stage.audience(), ctx.message("find", Messages.comp("zone", target.display())),
                    ctx.message("intro-2"), 4, 34, 6);
            ctx.sounds().play(stage.audience(), "pulse.reveal");
            for (Cuboid tile : game.tiles.getOrDefault(target, List.of())) {
                Location at = new Location(ctx.world(), tile.minX() + tile.sizeX() / 2.0, tile.maxY() + 1.01,
                        tile.minZ() + tile.sizeZ() / 2.0);
                BlockDisplay glow = stage.scene(ctx.entities().block(at, target.glass().createBlockData(),
                        Transforms.box(tile.sizeX(), 0.05f, tile.sizeZ()), d -> {
                            d.setBrightness(new Display.Brightness(15, 15));
                            d.setGlowing(true);
                            d.setGlowColorOverride(target.color());
                        }));
                if (glow != null) {
                    overlays.add(glow);
                }
                if (overlays.size() >= 12) {
                    break;
                }
            }
        });
        scene.shownCaption(called, "intro-2", 38);
        scene.during(called + 4, drop, 8, (stage, t) -> {
            for (BlockDisplay glow : overlays) {
                if (glow.isValid()) {
                    glow.setGlowing((t / 8) % 2 == 0);
                }
            }
        });
        scene.cue(called + 4, stage -> actors[0].moveTo(scene.loc(safe), 24));
        scene.cue(called + 30, stage -> IntroKit.correct(ctx, actors[0]));
        scene.beat(called + 28, "one player reaches the called colour");

        scene.cue(drop, stage -> {
            ctx.sounds().play(stage.audience(), "pulse.drop");
            for (Cuboid tile : game.tiles.getOrDefault(other, List.of())) {
                Location at = new Location(ctx.world(), tile.center().x(), tile.maxY() + 0.6, tile.center().z());
                ctx.fx().cosmetic(Particle.BLOCK, at, 10, 1.2, 0.05, other.solid().createBlockData());
            }
            IntroKit.wrong(ctx, actors[1]);
            // the other colours really open up for the audience (shown, not placed), so the player
            // falls through a hole instead of through a tile that is still there
            List<Location> open = new ArrayList<>();
            for (Map.Entry<ColorZone, List<Cuboid>> colour : game.tiles.entrySet()) {
                if (colour.getKey() == target) {
                    continue;
                }
                for (Cuboid tile : colour.getValue()) {
                    for (int x = tile.minX(); x <= tile.maxX() && open.size() < 900; x++) {
                        for (int z = tile.minZ(); z <= tile.maxZ() && open.size() < 900; z++) {
                            open.add(new Location(ctx.world(), x, tile.maxY(), z));
                        }
                    }
                }
            }
            stage.fakeBlocks(open, Material.AIR.createBlockData());
            actors[1].knockAway(scene.loc(unsafe.add(-0.6, -6, -0.6)), 0.3, 18);
        });
        // and come back, as they do in the game, before the PUSH example
        scene.cue(drop + 20, stage -> stage.restoreFakeBlocks());
        scene.caption(drop, "intro-3", 38);
        scene.beat(drop, "the other colours drop");

        // the PUSH: a rival comes back onto the safe tile and is knocked off it
        scene.cue(drop + 22, stage -> {
            actors[1].remove();
            actors[1] = Actor.spawn(stage, scene.loc(safe.add(1.4, 0, 0)), Component.text("Player"));
            actors[0].hold(new ItemStack(Material.BREEZE_ROD));
            actors[0].face(actors[1].location());
        });
        scene.caption(push - 2, "intro-4", 38);
        scene.cue(push + 10, stage -> {
            actors[0].swing();
            ctx.sounds().play(stage.audience(), "pulse.push");
            ctx.fx().important(Particle.GUST, actors[1].location().add(0, 1, 0), 1, 0, 0, null);
            actors[1].knockAway(scene.loc(safe.add(5, 0, 0)), 0.8, 12);
        });
        scene.beat(push + 10, "push knocks a rival off");
        scene.cue(push + 34, stage -> game.cycleLabels(false));
        return scene.finish(push + 36);
    }

    private static Vec3 tileCentre(Map<ColorZone, List<Cuboid>> tiles, ColorZone zone, Vec3 fallback) {
        List<Cuboid> list = tiles.get(zone);
        if (list == null || list.isEmpty()) {
            return fallback;
        }
        Cuboid t = list.get(0);
        return new Vec3(t.minX() + t.sizeX() / 2.0, t.maxY() + 1, t.minZ() + t.sizeZ() / 2.0);
    }
}
