package com.cuffcl.arcade.game.games.balley;

import com.cuffcl.arcade.animation.Effects;
import com.cuffcl.arcade.animation.Transforms;
import com.cuffcl.arcade.cinematic.Actor;
import com.cuffcl.arcade.cinematic.CinematicScript;
import com.cuffcl.arcade.cinematic.IntroKit;
import com.cuffcl.arcade.cinematic.Scene;
import com.cuffcl.arcade.game.GameContext;
import com.cuffcl.arcade.util.Vec3;
import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.Display;

/**
 * Balley intro (about 7.5 s): the ball appears in the centre and flies at the player it chases; the
 * camera rides behind that player as it closes in; they turn towards a second player and hit it -
 * burst, streak - and it flies off level, the way they looked, after that player; the second player does
 * nothing and is blasted. Low over-the-shoulder camera so the swing and the new direction read clearly.
 */
final class BalleyIntro {

    private BalleyIntro() {
    }

    static CinematicScript script(GameContext ctx, BalleyGame game) {
        Scene scene = new Scene(ctx);
        Location spawnLoc = game.ballSpawn();
        Vec3 spawn = new Vec3(spawnLoc.getX(), spawnLoc.getY(), spawnLoc.getZ());
        Vec3 a = IntroKit.floor(scene, 0, 4.5);
        Vec3 b = IntroKit.floor(scene, 130, 4.5);
        Actor[] actors = new Actor[2];
        Display[] tnt = new Display[1];
        int hit = 46;
        int boom = 70;
        // the ball flies at one height, in the intro as in the game
        Vec3 chestA = new Vec3(a.x(), spawn.y(), a.z());
        Vec3 nearA = chestA.add(spawn.subtract(chestA).normalize().multiply(1.3));
        Vec3 chestB = new Vec3(b.x(), spawn.y(), b.z());

        // behind the target as the ball comes in, then turning with the deflection towards B
        Vec3 behindA = a.add(a.subtract(scene.at(0, 0, 0)).normalize().multiply(3.2)).add(0, 1.9, 0);
        scene.camera(0, scene.around(330, 7.5, 3.5), spawn)
                .camera(24, behindA, spawn.add(0, -0.6, 0))
                .camera(hit, behindA.add(0, -0.2, 0), nearA)
                .camera(boom, scene.around(60, 6.5, 2.4), chestB)
                .camera(boom + 30, scene.around(75, 7.5, 3.0), chestB);
        scene.cue(0, stage -> {
            actors[0] = Actor.spawn(stage, scene.loc(a), Component.text("Player"));
            actors[1] = Actor.spawn(stage, scene.loc(b), Component.text("Player"));
            actors[0].face(spawnLoc);
            actors[1].face(spawnLoc);
            tnt[0] = stage.scene(ctx.entities().block(spawnLoc, Material.TNT.createBlockData(), Transforms.centered(0.9f),
                    d -> {
                        d.setTeleportDuration(1);
                        d.setBrightness(new Display.Brightness(15, 15));
                        d.setGlowing(true);
                        d.setGlowColorOverride(Color.fromRGB(255, 60, 40));
                    }));
            ctx.sounds().play(stage.audience(), "blast.spawn");
        });
        scene.caption(4, "intro-1", 38);
        scene.cue(16, stage -> ctx.sounds().play(stage.audience(), "blast.warning"));
        IntroKit.glide(scene, tnt, 18, hit, spawn, nearA, 0.5);
        scene.cue(hit - 8, stage -> actors[0].face(scene.loc(b)));
        scene.cue(hit, stage -> deflect(ctx, actors[0], nearA, chestB));
        scene.caption(hit, "intro-2", 38);
        scene.beat(hit, "hit: the ball turns the way the player looks");

        IntroKit.glide(scene, tnt, hit + 1, boom, nearA, chestB, 0.3);
        scene.cue(boom, stage -> {
            Effects.explosion(ctx, scene.loc(chestB), "blast.boom");
            if (tnt[0] != null) {
                ctx.entities().remove(tnt[0]);
            }
            actors[1].knockAway(scene.loc(b.add(b.subtract(scene.at(0, 0, 0)).normalize().multiply(4))), 2.6, 14);
        });
        scene.caption(hit + 38, "intro-3", 36);
        scene.beat(boom, "a ball that is not hit back explodes");
        return scene.finish(hit + 38 + 36);
    }

    private static void deflect(GameContext ctx, Actor actor, Vec3 at, Vec3 toward) {
        actor.swing();
        Location l = new Location(ctx.world(), at.x(), at.y(), at.z());
        ctx.sounds().playAt(ctx.viewers(), "blast.deflect", l);
        ctx.sounds().playAt(ctx.viewers(), "blast.whoosh", l);
        ctx.fx().important(Particle.FLASH, l, 1, 0, 0, Color.fromRGB(255, 230, 160));
        ctx.fx().important(Particle.CRIT, l, 12, 0.25, 0.35, null);
        Vec3 dir = toward.subtract(at).normalize().multiply(2.5);
        ctx.fx().line(l, l.clone().add(dir.x(), dir.y(), dir.z()), 0.3, Particle.ELECTRIC_SPARK, null, false);
        Effects.ring(ctx, l, 1.4, Color.fromRGB(255, 220, 120), false);
    }
}
