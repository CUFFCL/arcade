package com.cuffcl.arcade.game.games.corecollapse;

import com.cuffcl.arcade.animation.Effects;
import com.cuffcl.arcade.cinematic.Actor;
import com.cuffcl.arcade.cinematic.CinematicScript;
import com.cuffcl.arcade.cinematic.IntroKit;
import com.cuffcl.arcade.cinematic.Scene;
import com.cuffcl.arcade.fx.SessionFx;
import com.cuffcl.arcade.game.GameContext;
import com.cuffcl.arcade.util.Vec3;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Particle;

/**
 * Core Collapse intro (about 7.5 s): the reactor core charges (rising hum, swelling), contracts,
 * flashes and fires a shockwave ring along the floor; two players jump it as it reaches them. The
 * core fires again: one jumps, the other stands still and is launched. The camera sits at floor
 * level beside the players, so the ring's height and the jump read clearly.
 */
final class CoreCollapseIntro {

    /** Speed of the demonstration waves (blocks per tick). */
    private static final double SPEED = 0.32;

    private CoreCollapseIntro() {
    }

    static CinematicScript script(GameContext ctx, CoreCollapseGame game) {
        Scene scene = new Scene(ctx);
        Location coreLoc = game.coreLocation();
        Vec3 core = new Vec3(coreLoc.getX(), coreLoc.getY(), coreLoc.getZ());
        double r = Math.max(5, game.floorRadius);
        double actorR = Math.min(r - 2, 6.5);
        Vec3 jumper = IntroKit.floor(scene, 0, actorR);
        Vec3 stander = IntroKit.floor(scene, 28, actorR);
        Actor[] actors = new Actor[2];
        int travel = (int) Math.round((actorR - 3) / SPEED);
        int fire1 = 36;
        int fire2 = 68;

        // on the core while it charges, then down to floor level beside the two players
        Vec3 side = jumper.add(stander).multiply(0.5);
        Vec3 out = side.subtract(scene.at(0, 0, 0)).normalize();
        Vec3 tangent = new Vec3(-out.z(), 0, out.x());
        scene.camera(0, scene.around(200, Math.min(r * 0.7, 9), 3.2), core)
                .camera(fire1 - 8, scene.around(212, Math.min(r * 0.6, 8), 2.6), core)
                .cut(fire1 + 6, side.add(tangent.multiply(-5)).add(out.multiply(1.5)).add(0, 0.7, 0), side.add(0, 0.9, 0))
                .camera(fire2 + travel + 30, side.add(tangent.multiply(-5.8)).add(out.multiply(2)).add(0, 1.0, 0),
                        side.add(0, 0.8, 0));
        scene.cue(0, stage -> {
            actors[0] = Actor.spawn(stage, scene.loc(jumper), Component.text("Player"));
            actors[1] = Actor.spawn(stage, scene.loc(stander), Component.text("Player"));
            actors[0].face(coreLoc);
            actors[1].face(coreLoc);
        });
        scene.caption(2, "intro-1", 36);
        scene.during(4, fire1 - 8, 6, (stage, t) -> {
            game.pulseCore(3.0f + (t - 4) / 30f);
            ctx.sounds().playAt(stage.audience(), "core.charge-pulse", coreLoc, 0.8f + (t - 4) / 50f);
            ctx.fx().cosmetic(Particle.REVERSE_PORTAL, coreLoc, 12, 1.2, 0.05, null);
        });
        wave(scene, ctx, game, fire1, travel);
        scene.cue(fire1 + travel - 5, stage -> {
            actors[0].hop(1.25, 12);
            actors[1].hop(1.25, 12);
        });
        scene.caption(fire1, "intro-2", 36);
        scene.beat(fire1 + travel, "both jump the first ring");
        wave(scene, ctx, game, fire2, travel);
        scene.cue(fire2 + travel - 5, stage -> actors[0].hop(1.25, 12));
        scene.cue(fire2 + travel, stage -> {
            Location at = actors[1].location();
            Effects.explosion(ctx, at.clone().add(0, 0.6, 0), "core.hit");
            Vec3 away = stander.subtract(scene.at(0, 0, 0)).normalize().multiply(5);
            actors[1].knockAway(scene.loc(stander.add(away)), 2.8, 16);
        });
        scene.caption(fire2 + 4, "intro-3", 38);
        scene.beat(fire2 + travel, "second ring: the one who stands still is launched");
        return scene.finish(fire2 + 42);
    }

    /** Charge flash, then a ring rolling out from the core along the floor. */
    private static void wave(Scene scene, GameContext ctx, CoreCollapseGame game, int fire, int travel) {
        Location coreLoc = game.coreLocation();
        scene.cue(fire - 5, stage -> game.pulseCore(1.9f));
        scene.cue(fire, stage -> {
            ctx.fx().important(Particle.FLASH, coreLoc, 1, 0, 0, CoreCollapseGame.PURPLE);
            ctx.sounds().playAt(stage.audience(), "core.wave", coreLoc);
            game.pulseCore(3.4f);
        });
        scene.during(fire, fire + travel + 12, 2, (stage, t) -> {
            double radius = 3 + (t - fire) * SPEED;
            Location ring = scene.loc(scene.at(0, 0.35, 0));
            ctx.fx().ring(ring, radius, (int) Math.min(64, 12 + radius * 4), Particle.DUST,
                    SessionFx.dust(CoreCollapseGame.PURPLE, 1.6f), true);
            if ((t - fire) % 6 == 0) {
                ctx.fx().ring(ring.clone().add(0, 0.6, 0), radius - 0.3, 24, Particle.END_ROD, null, false);
            }
        });
    }
}
