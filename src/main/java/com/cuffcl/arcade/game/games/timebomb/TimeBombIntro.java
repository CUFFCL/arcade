package com.cuffcl.arcade.game.games.timebomb;

import com.cuffcl.arcade.animation.Transforms;
import com.cuffcl.arcade.cinematic.Actor;
import com.cuffcl.arcade.cinematic.CinematicScript;
import com.cuffcl.arcade.cinematic.IntroKit;
import com.cuffcl.arcade.cinematic.Scene;
import com.cuffcl.arcade.game.GameContext;
import com.cuffcl.arcade.util.Vec3;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;

/**
 * Time Bomb intro (about 7.5 s): a player's own clock floats over their head counting down, ticking
 * faster and turning red; a time fragment appears nearby with a chime; they run to it - a golden
 * time swirl - and the clock jumps up by three seconds. A slow, steady dolly that keeps the clock
 * and the fragment in one frame, while the big vault clock turns.
 */
final class TimeBombIntro {

    private TimeBombIntro() {
    }

    static CinematicScript script(GameContext ctx, TimeBombGame game) {
        Scene scene = new Scene(ctx);
        Vec3 start = scene.at(-2.5, 0, 1.5);
        Vec3 fragment = scene.at(3, 0, -1.5);
        Actor[] actor = new Actor[1];
        TextDisplay[] timer = new TextDisplay[1];
        ItemDisplay[] clock = new ItemDisplay[1];
        double[] seconds = {6.0};
        int appear = 34;
        int pickup = 76;

        Vec3 between = start.add(fragment).multiply(0.5).add(0, 1.6, 0);
        scene.camera(0, between.add(-1.5, 1.5, 6.5), start.add(0, 2.2, 0))
                .camera(appear + 10, between.add(0.5, 1.4, 6.0), between)
                .camera(pickup + 40, between.add(2.0, 1.2, 5.0), fragment.add(0, 1.8, 0));
        scene.cue(0, stage -> {
            actor[0] = Actor.spawn(stage, scene.loc(start), Component.text("Player"));
            actor[0].face(scene.loc(fragment));
            timer[0] = IntroKit.label(stage, actor[0].location().add(0, 2.7, 0), time(seconds[0]), 1.8f);
            game.spinClock(80, 4);
        });
        scene.caption(4, "intro-1", 36);
        scene.during(4, pickup - 1, 4, (stage, t) -> {
            seconds[0] = Math.max(1.5, seconds[0] - 0.2);
            if (timer[0] != null && timer[0].isValid()) {
                timer[0].text(time(seconds[0]));
                timer[0].teleport(actor[0].location().add(0, 2.7, 0));
            }
            if (t % (seconds[0] < 3 ? 8 : 16) == 0) {
                ctx.sounds().play(stage.audience(), "clock.tick", 1.0f + (6 - (float) seconds[0]) * 0.1f);
            }
        });
        scene.cue(appear, stage -> {
            Location at = scene.loc(fragment.add(0, 0.7, 0));
            clock[0] = stage.scene(ctx.entities().item(at, new ItemStack(Material.CLOCK), Transforms.item(0.9f), d -> {
                d.setBrightness(new Display.Brightness(15, 15));
                d.setGlowing(true);
                d.setGlowColorOverride(Color.fromRGB(255, 200, 40));
            }));
            ctx.fx().important(Particle.END_ROD, at, 8, 0.25, 0.04, null);
            ctx.sounds().play(stage.audience(), "clock.fragment-spawn");
        });
        scene.caption(appear + 6, "intro-2", 36);
        scene.cue(appear + 8, stage -> actor[0].moveTo(scene.loc(fragment), pickup - appear - 8));
        scene.cue(pickup, stage -> {
            Location at = scene.loc(fragment.add(0, 1, 0));
            if (clock[0] != null) {
                ctx.entities().remove(clock[0]);
            }
            for (int i = 0; i < 12; i++) {
                double a = i * Math.PI / 6;
                ctx.fx().important(Particle.WAX_OFF, at.clone().add(Math.cos(a) * 0.8, i * 0.12, Math.sin(a) * 0.8), 1,
                        0, 0, null);
            }
            seconds[0] += 3;
            if (timer[0] != null && timer[0].isValid()) {
                timer[0].teleport(actor[0].location().add(0, 2.7, 0));
                timer[0].text(Component.text("+3s  ", NamedTextColor.GOLD).append(time(seconds[0])));
            }
            ctx.sounds().play(stage.audience(), "clock.fragment");
        });
        scene.caption(pickup, "intro-3", 38);
        scene.beat(pickup, "pickup: the clock jumps up by 3 seconds");
        return scene.finish(pickup + 38);
    }

    private static Component time(double s) {
        NamedTextColor color = s <= 3 ? NamedTextColor.RED : s <= 5 ? NamedTextColor.GOLD : NamedTextColor.YELLOW;
        return Component.text(String.format(Locale.ROOT, "%.1f", s), color);
    }
}
