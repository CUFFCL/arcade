package com.cuffcl.arcade.game.games.hotpotato;

import com.cuffcl.arcade.animation.Effects;
import com.cuffcl.arcade.animation.Transforms;
import com.cuffcl.arcade.cinematic.Actor;
import com.cuffcl.arcade.cinematic.CinematicScript;
import com.cuffcl.arcade.cinematic.IntroKit;
import com.cuffcl.arcade.cinematic.Scene;
import com.cuffcl.arcade.game.GameContext;
import com.cuffcl.arcade.util.Vec3;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;

/**
 * Hot Potato intro (about 7.5 s): three players close together; a glowing potato appears over one
 * of them, who steps up and hits the next one - the potato arcs across with a flame streak; the
 * fuse ticks faster while the potato swells, and it explodes on whoever holds it. Close, warm,
 * handheld-feeling camera that drifts round the trio and pushes in on the explosion.
 */
final class HotPotatoIntro {

    private HotPotatoIntro() {
    }

    static CinematicScript script(GameContext ctx) {
        Scene scene = new Scene(ctx);
        Vec3 a = IntroKit.floor(scene, 90, 2.4);
        Vec3 b = IntroKit.floor(scene, 210, 2.4);
        Vec3 c = IntroKit.floor(scene, 330, 2.4);
        Vec3 mid = scene.at(0, 1.3, 0);
        Actor[] actors = new Actor[3];
        Display[] potato = new Display[1];
        int hit = 36;
        int boom = 80;

        // drift round the trio, then push in on the holder at the explosion
        scene.camera(0, scene.around(70, 6.5, 2.8), mid)
                .camera(hit, scene.around(120, 5.5, 2.4), mid)
                .camera(boom - 8, scene.around(165, 5.0, 2.2), b.add(0, 1.4, 0))
                .camera(boom + 30, scene.around(180, 6.5, 3.0), b.add(0, 1.2, 0));
        scene.cue(0, stage -> {
            actors[0] = Actor.spawn(stage, scene.loc(a), Component.text("Player"));
            actors[1] = Actor.spawn(stage, scene.loc(b), Component.text("Player"));
            actors[2] = Actor.spawn(stage, scene.loc(c), Component.text("Player"));
            for (Actor actor : actors) {
                actor.face(scene.loc(scene.at(0, 0, 0)));
            }
        });
        scene.cue(4, stage -> {
            ItemDisplay d = ctx.entities().item(scene.loc(a.add(0, 2.5, 0)), new ItemStack(Material.BAKED_POTATO),
                    Transforms.item(0.9f), e -> {
                        e.setTeleportDuration(1);
                        e.setBrightness(new Display.Brightness(15, 15));
                        e.setGlowing(true);
                        e.setGlowColorOverride(HotPotatoGame.ORANGE);
                    });
            potato[0] = stage.scene(d);
            ctx.sounds().play(stage.audience(), "potato.receive");
        });
        scene.caption(4, "intro-1", 36);
        scene.beat(4, "potato appears over the first player");

        // the holder steps up to the next player and hits them: the potato arcs across
        Vec3 near = b.add(a.subtract(b).normalize().multiply(1.4));
        scene.cue(20, stage -> actors[0].moveTo(scene.loc(near), 14));
        scene.during(21, hit, 1, (stage, t) -> {
            if (potato[0] != null && potato[0].isValid()) {
                potato[0].teleport(actors[0].location().add(0, 2.5, 0));
            }
        });
        scene.cue(hit, stage -> {
            actors[0].face(actors[1].location());
            actors[0].swing();
            ctx.sounds().play(stage.audience(), "potato.pass");
            ctx.fx().important(Particle.CRIT, actors[1].location().add(0, 1.2, 0), 10, 0.3, 0.2, null);
        });
        IntroKit.glide(scene, potato, hit + 1, hit + 8, near.add(0, 2.5, 0), b.add(0, 2.5, 0), 0.9);
        scene.during(hit + 1, hit + 8, 1, (stage, t) -> {
            if (potato[0] != null && potato[0].isValid()) {
                ctx.fx().cosmetic(Particle.FLAME, potato[0].getLocation(), 2, 0.05, 0.0, null);
            }
        });
        scene.caption(hit + 2, "intro-2", 38);
        scene.beat(hit, "hit: the potato passes");

        // the fuse runs down: ticks speed up, the potato swells and glows
        scene.during(4, 56, 10, (stage, t) -> ctx.sounds().play(stage.audience(), "potato.tick", 1.0f));
        scene.during(58, boom - 2, 4, (stage, t) -> {
            ctx.sounds().play(stage.audience(), "potato.tick", 1.3f + (t - 58) / 40f);
            if (potato[0] != null && potato[0].isValid()) {
                Transforms.animate(potato[0], Transforms.item((t / 4) % 2 == 0 ? 1.5f : 1.0f), 2);
                ctx.fx().cosmetic(Particle.LAVA, potato[0].getLocation(), 1, 0.1, 0.0, null);
            }
        });
        scene.cue(boom, stage -> {
            Location at = scene.loc(b.add(0, 1.6, 0));
            Effects.explosion(ctx, at, "potato.explode");
            ctx.fx().important(Particle.FLASH, at, 1, 0, 0, HotPotatoGame.ORANGE);
            if (potato[0] != null) {
                ctx.entities().remove(potato[0]);
            }
            Vec3 away = b.subtract(scene.at(0, 0, 0)).normalize().multiply(4);
            actors[1].knockAway(scene.loc(b.add(away)), 2.2, 14);
        });
        scene.caption(boom, "intro-4", 36);
        scene.beat(boom, "explosion on the holder");
        return scene.finish(boom + 36);
    }
}
