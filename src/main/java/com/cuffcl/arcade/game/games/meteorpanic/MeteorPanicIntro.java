package com.cuffcl.arcade.game.games.meteorpanic;

import com.cuffcl.arcade.animation.Effects;
import com.cuffcl.arcade.animation.Transforms;
import com.cuffcl.arcade.cinematic.Actor;
import com.cuffcl.arcade.cinematic.CinematicScript;
import com.cuffcl.arcade.cinematic.IntroKit;
import com.cuffcl.arcade.cinematic.Scene;
import com.cuffcl.arcade.fx.SessionFx;
import com.cuffcl.arcade.game.GameContext;
import com.cuffcl.arcade.util.Vec3;
import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;

/**
 * Meteor Panic intro (about 8 s): a red zone is marked on the floor between two players; the
 * camera tilts up to a glowing rock high in the sky; it comes in at an angle, accelerating, with a
 * fire trail, while one player walks out of the zone and the other stays; impact - flash, rings,
 * debris - and the one who stayed is thrown out. Tilt-up / tilt-down language: ground, sky, ground.
 */
final class MeteorPanicIntro {

    private MeteorPanicIntro() {
    }

    static CinematicScript script(GameContext ctx, MeteorPanicGame game) {
        Scene scene = new Scene(ctx);
        double floorY = game.floorY();
        Vec3 impact = new Vec3(ctx.center().getX() + 3, floorY + 0.8, ctx.center().getZ());
        Vec3 ground = new Vec3(impact.x(), floorY, impact.z());
        Vec3 sky = MeteorFall.start(impact, 22, 6, Math.toRadians(200));
        Vec3 leaver = ground.add(0.8, 0, 0.6);
        Vec3 stayer = ground.add(-0.6, 0, -0.6);
        double radius = 2.5;
        int fallStart = 58;
        int fallTicks = 24;
        int impactTick = fallStart + fallTicks;
        Actor[] actors = new Actor[2];
        BlockDisplay[] marker = new BlockDisplay[1];
        BlockDisplay[] rock = new BlockDisplay[1];
        Vec3[] drawn = {sky};

        // ground, tilt up to the rock, follow it down onto the zone
        Vec3 cam = ground.add(-6.5, 3.2, -6.5);
        scene.camera(0, cam, ground)
                .camera(30, cam.add(0, -0.5, 0), ground.add(0, 2, 0))
                .camera(fallStart, cam.add(0.4, -0.8, 0.4), sky.add(0, -6, 0))
                .camera(impactTick, cam.add(0.6, -0.4, 0.6), ground.add(0, 0.8, 0))
                .camera(impactTick + 36, cam.add(-0.4, 0.4, -0.4), ground);
        scene.cue(0, stage -> {
            actors[0] = Actor.spawn(stage, scene.loc(leaver), Component.text("Player"));
            actors[1] = Actor.spawn(stage, scene.loc(stayer), Component.text("Player"));
            marker[0] = stage.scene(ctx.entities().block(scene.loc(ground), Material.RED_STAINED_GLASS.createBlockData(),
                    Transforms.flat(0.2f, 0.06f), d -> {
                        d.setBrightness(new Display.Brightness(15, 15));
                        d.setGlowing(true);
                        d.setGlowColorOverride(Color.RED);
                    }));
            ctx.sounds().play(stage.audience(), "meteor.warning");
            rock[0] = stage.scene(ctx.entities().block(scene.loc(sky), Material.MAGMA_BLOCK.createBlockData(),
                    Transforms.centered(0.8f), d -> {
                        d.setTeleportDuration(1);
                        d.setBrightness(new Display.Brightness(15, 15));
                        d.setGlowing(true);
                        d.setGlowColorOverride(Color.fromRGB(255, 120, 30));
                    }));
        });
        scene.cue(2, stage -> Transforms.animate(marker[0], Transforms.flat((float) radius, 0.06f), 16));
        scene.caption(4, "intro-1", 38);
        scene.during(4, impactTick, 4, (stage, t) -> ctx.fx().ring(scene.loc(ground.add(0, 0.15, 0)), radius, 20,
                Particle.DUST, SessionFx.dust(t > impactTick - 20 ? Color.RED : Color.fromRGB(255, 90, 30), 1.3f), true));
        scene.caption(42, "intro-2", 36);
        scene.cue(fallStart, stage -> {
            ctx.sounds().playAt(stage.audience(), "meteor.fall", scene.loc(ground));
            Transforms.animate(rock[0], Transforms.centered(1.7f), fallTicks);
        });
        scene.cue(fallStart - 4, stage -> actors[0].moveTo(scene.loc(ground.add(radius + 2.5, 0, 1.5)), 20));
        scene.during(fallStart, impactTick - 1, 1, (stage, t) -> {
            Vec3 next = MeteorFall.position(sky, impact, MeteorFall.progressSentAt(t, impactTick, fallTicks));
            if (rock[0] != null && rock[0].isValid()) {
                rock[0].teleport(scene.loc(next));
            }
            // the trail ends where the rock is drawn now (it reaches "next" one tick later)
            ctx.fx().cosmetic(Particle.TRAIL, scene.loc(drawn[0].add(next.subtract(drawn[0]).multiply(-0.8))), 2, 0.1,
                    0.0, new Particle.Trail(scene.loc(drawn[0]), Color.fromRGB(255, 140, 40), 6));
            ctx.fx().important(Particle.SMOKE, scene.loc(drawn[0]), 1, 0.1, 0.0, null);
            drawn[0] = next;
        });
        scene.cue(impactTick, stage -> {
            Location at = scene.loc(ground.add(0, 0.5, 0));
            ctx.fx().important(Particle.FLASH, at, 1, 0, 0, Color.fromRGB(255, 200, 120));
            Effects.explosion(ctx, at, "meteor.impact");
            for (int i = 0; i < 3; i++) {
                int step = i;
                ctx.tasks().later(i * 2L, () -> Effects.ring(ctx, scene.loc(ground.add(0, 0.2, 0)), radius + 0.6 + step,
                        Color.fromRGB(255, 120 + step * 40, 30), false));
            }
            if (rock[0] != null) {
                ctx.entities().remove(rock[0]);
            }
            actors[1].knockAway(scene.loc(stayer.add(-3, 0, -3)), 2.4, 14);
            IntroKit.correct(ctx, actors[0]);
        });
        scene.caption(impactTick - 4, "intro-3", 38);
        scene.beat(impactTick, "impact: the one who left is safe");
        return scene.finish(impactTick + 34);
    }
}
