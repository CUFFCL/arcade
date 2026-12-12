package com.cuffcl.arcade.game.games.riftrun;

import com.cuffcl.arcade.animation.Effects;
import com.cuffcl.arcade.animation.Transforms;
import com.cuffcl.arcade.cinematic.Actor;
import com.cuffcl.arcade.cinematic.CinematicScript;
import com.cuffcl.arcade.cinematic.IntroKit;
import com.cuffcl.arcade.cinematic.Scene;
import com.cuffcl.arcade.fx.SessionFx;
import com.cuffcl.arcade.game.ColorZone;
import com.cuffcl.arcade.game.GameContext;
import com.cuffcl.arcade.session.SessionHud;
import com.cuffcl.arcade.util.Vec3;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;

/**
 * Rift Run intro (about 8.5 s): rifts tear open one after another with portal distortion while the
 * camera swings round the chamber; a prompt names a colour and the right rift flares with a beam;
 * one player runs into it (entry burst), the other into a wrong one, which darkens and pulls them
 * through. A circling camera that settles between the two rifts.
 */
final class RiftRunIntro {

    private RiftRunIntro() {
    }

    static CinematicScript script(GameContext ctx, RiftRunGame game) {
        Scene scene = new Scene(ctx);
        List<Vec3> slots = game.slots.isEmpty() ? List.of(scene.at(4, 0, 0), scene.at(-4, 0, 0)) : game.slots;
        int count = Math.min(slots.size(), Math.min(4, RiftRunGame.PALETTE.size()));
        Vec3 right = slots.get(0);
        Vec3 wrong = slots.get(Math.min(1, slots.size() - 1));
        ColorZone correct = RiftRunGame.PALETTE.get(0);
        float radius = (float) game.tuning.riftRadius();
        Vec3 between = right.add(wrong).multiply(0.5);
        Actor[] actors = new Actor[2];
        int prompt = 36;
        int enter = 72;
        int pulled = 92;

        scene.orbit(0, prompt, scene.at(0, 0.5, 0), 8.5, 120, 60, 5.5);
        scene.camera(enter, between.add(-3, 3.5, 6.5), between.add(0, 0.5, 0))
                .camera(pulled + 38, between.add(-2, 3.0, 6.0), wrong.add(0, 0.5, 0));
        for (int i = 0; i < count; i++) {
            int index = i;
            scene.cue(4 + i * 5, stage -> {
                Location at = scene.loc(slots.get(index));
                BlockDisplay d = stage.scene(ctx.entities().block(at, RiftRunGame.PALETTE.get(index).glass().createBlockData(),
                        Transforms.flat(0.2f, 0.1f), e -> {
                            e.setBrightness(new Display.Brightness(15, 15));
                            e.setGlowing(true);
                            e.setGlowColorOverride(RiftRunGame.PALETTE.get(index).color());
                        }));
                if (d != null) {
                    ctx.tasks().later(1, () -> Transforms.animate(d, Transforms.flat(radius, 0.1f), 8));
                }
                ctx.fx().cosmetic(Particle.REVERSE_PORTAL, at.clone().add(0, 0.5, 0), 20, 0.6, 0.05, null);
                ctx.sounds().playAt(stage.audience(), "rift.open", at);
            });
        }
        scene.during(8, pulled + 30, 4, (stage, t) -> {
            for (int i = 0; i < count; i++) {
                Vec3 s = slots.get(i);
                double a = t * 0.25 + i;
                Location p = scene.loc(s.add(Math.cos(a) * radius * 0.8, 0.3, Math.sin(a) * radius * 0.8));
                ctx.fx().cosmetic(Particle.PORTAL, p, 2, 0.05, 0.3, null);
            }
        });
        scene.cue(0, stage -> {
            actors[0] = Actor.spawn(stage, scene.loc(between.add(0.6, 0, 0.6)), Component.text("Player"));
            actors[1] = Actor.spawn(stage, scene.loc(between.add(-0.6, 0, -0.6)), Component.text("Player"));
        });
        scene.caption(2, "intro-1", 34);
        scene.cue(prompt, stage -> {
            SessionHud.title(stage.audience(), Component.text("ENTER ").append(correct.display()), ctx.message("intro-2"),
                    4, 34, 6);
            ctx.sounds().play(stage.audience(), "rift.prompt");
            Effects.beam(ctx, scene.loc(right), 10, correct.color(), true);
        });
        scene.shownCaption(prompt, "intro-2", 36);
        scene.during(prompt + 4, enter + 20, 6, (stage, t) -> ctx.fx().ring(scene.loc(right.add(0, 0.2, 0)), radius + 0.3,
                24, Particle.DUST, SessionFx.dust(correct.color(), 1.4f), true));
        scene.cue(prompt + 8, stage -> {
            actors[0].moveTo(scene.loc(right), enter - prompt - 8);
            actors[1].moveTo(scene.loc(wrong), enter - prompt - 8);
        });
        scene.cue(enter, stage -> {
            Location at = scene.loc(right.add(0, 1, 0));
            ctx.fx().important(Particle.REVERSE_PORTAL, at, 30, 0.4, 0.2, null);
            ctx.fx().important(Particle.FLASH, at, 1, 0, 0, correct.color());
            ctx.sounds().playAt(stage.audience(), "rift.enter", at);
            IntroKit.correct(ctx, actors[0]);
        });
        scene.beat(enter, "right rift: safe");
        scene.caption(pulled - 6, "intro-3", 38);
        scene.cue(pulled, stage -> {
            Location at = scene.loc(wrong.add(0, 0.6, 0));
            ctx.fx().important(Particle.DUST, at, 20, 0.6, 0, SessionFx.dust(Color.fromRGB(30, 0, 40), 2.0f));
            ctx.fx().important(Particle.SQUID_INK, at, 8, 0.4, 0.05, null);
            ctx.sounds().playAt(stage.audience(), "rift.collapse", at);
            IntroKit.wrong(ctx, actors[1]);
            actors[1].knockAway(scene.loc(wrong.add(0, -5, 0)), 0.2, 16);
        });
        scene.beat(pulled, "wrong rift pulls the player in");
        return scene.finish(pulled + 32);
    }
}
