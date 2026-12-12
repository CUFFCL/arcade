package com.cuffcl.arcade.game.games.beaconblitz;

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
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;

/**
 * Beacon Blitz intro (about 7.5 s): a dead beacon; a power surge brings it on with a beam and its
 * ring; a player runs into the ring and a score climbs over their head (+1.0/s); a second player
 * joins and both read +0.5/s. A rising crane shot that starts low on the beacon and lifts to show
 * the ring and both scorers.
 */
final class BeaconBlitzIntro {

    private BeaconBlitzIntro() {
    }

    static CinematicScript script(GameContext ctx, BeaconBlitzGame game) {
        Scene scene = new Scene(ctx);
        Vec3 beacon = game.points.isEmpty() ? scene.at(0, 0, 0) : game.points.get(0).vec();
        Vec3 toCentre = scene.at(0, 0, 0).subtract(beacon);
        Vec3 out = toCentre.lengthSquared() < 1 ? new Vec3(1, 0, 0) : toCentre.normalize();
        Vec3 side = new Vec3(-out.z(), 0, out.x());
        Vec3 runFrom = beacon.add(out.multiply(game.radius + 4));
        Vec3 inside = beacon.add(out.multiply(Math.max(0.8, game.radius * 0.35)));
        Vec3 inside2 = beacon.add(side.multiply(Math.max(0.8, game.radius * 0.4)));
        Actor[] actors = new Actor[2];
        BlockDisplay[] core = new BlockDisplay[1];
        TextDisplay[] score = new TextDisplay[2];
        Location beaconLoc = scene.loc(beacon);
        int on = 14;
        int scoring = 44;
        int shared = 80;

        // crane: low on the beacon, rising to show the ring and the scorers
        scene.camera(0, beacon.add(out.multiply(5)).add(side.multiply(2)).add(0, 1.4, 0), beacon.add(0, 0.8, 0))
                .camera(scoring, beacon.add(out.multiply(6.5)).add(side.multiply(1.5)).add(0, 3.8, 0), beacon.add(0, 1, 0))
                .camera(shared + 40, beacon.add(out.multiply(6)).add(side.multiply(-1.5)).add(0, 5.5, 0), beacon);
        scene.cue(0, stage -> {
            core[0] = stage.scene(ctx.entities().block(beaconLoc, Material.GRAY_STAINED_GLASS.createBlockData(),
                    Transforms.box(1, 1, 1), d -> d.setBrightness(new Display.Brightness(6, 6))));
            actors[0] = Actor.spawn(stage, scene.loc(runFrom), Component.text("Player"));
            actors[0].face(beaconLoc);
        });
        scene.cue(on, stage -> {
            if (core[0] != null && core[0].isValid()) {
                core[0].setBlock(Material.BEACON.createBlockData());
                core[0].setBrightness(new Display.Brightness(15, 15));
            }
            ctx.sounds().playAt(stage.audience(), "beacon.activate", beaconLoc);
            Effects.beam(ctx, beaconLoc.clone().add(0, 1, 0), 14, BeaconBlitzGame.CYAN, true);
            Effects.ring(ctx, beaconLoc.clone().add(0, 0.2, 0), game.radius, BeaconBlitzGame.CYAN, true);
        });
        scene.caption(4, "intro-1", 36);
        scene.during(on + 2, shared + 40, 10, (stage, t) -> ctx.fx().ring(beaconLoc.clone().add(0, 0.15, 0), game.radius,
                28, Particle.DUST, SessionFx.dust(BeaconBlitzGame.CYAN, 1.2f), true));
        scene.cue(on + 6, stage -> actors[0].moveTo(scene.loc(inside), scoring - on - 6));
        scene.caption(scoring - 4, "intro-2", 38);
        scene.cue(scoring, stage -> score[0] = IntroKit.label(stage, actors[0].location().add(0, 2.6, 0),
                Component.text("+1.0/s", NamedTextColor.AQUA), 1.5f));
        scene.during(scoring, shared - 1, 10, (stage, t) -> {
            ctx.sounds().play(stage.audience(), "beacon.point", 1.0f + (t - scoring) / 80f);
            ctx.fx().important(Particle.END_ROD, actors[0].location().add(0, 2.1, 0), 3, 0.15, 0.02, null);
            ctx.fx().line(beaconLoc.clone().add(0, 1.2, 0), actors[0].location().add(0, 1, 0), 0.6, Particle.DUST,
                    SessionFx.dust(BeaconBlitzGame.CYAN, 0.7f), false);
        });
        scene.beat(scoring, "inside the ring: the score climbs");
        // a second player joins: the beacon's point per second is now shared
        scene.cue(shared - 18, stage -> {
            actors[1] = Actor.spawn(stage, scene.loc(beacon.add(side.multiply(game.radius + 3))), Component.text("Player"));
            actors[1].moveTo(scene.loc(inside2), 16);
        });
        scene.cue(shared, stage -> {
            if (score[0] != null && score[0].isValid()) {
                score[0].text(Component.text("+0.5/s", NamedTextColor.AQUA));
            }
            score[1] = IntroKit.label(stage, actors[1].location().add(0, 2.6, 0),
                    Component.text("+0.5/s", NamedTextColor.AQUA), 1.5f);
            ctx.sounds().play(stage.audience(), "beacon.point-shared");
        });
        scene.caption(shared, "intro-3", 38);
        scene.beat(shared, "two players share: 0.5 each");
        return scene.finish(shared + 38);
    }
}
