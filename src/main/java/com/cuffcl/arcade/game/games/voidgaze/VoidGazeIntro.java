package com.cuffcl.arcade.game.games.voidgaze;

import com.cuffcl.arcade.cinematic.Actor;
import com.cuffcl.arcade.cinematic.CinematicScript;
import com.cuffcl.arcade.cinematic.IntroKit;
import com.cuffcl.arcade.cinematic.Scene;
import com.cuffcl.arcade.fx.SessionFx;
import com.cuffcl.arcade.game.GameContext;
import com.cuffcl.arcade.util.Vec3;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/**
 * Void Gaze intro: the Eye hangs closed in the dark; it opens with a heartbeat and a beam sweeps to
 * a player standing in the open - they glow red and are taken; another player slips behind cover
 * and the beam stops at it; then that cover trembles and cracks as a hint that camping does not
 * last. Hidden and exposed spots are found on the real arena with the game's own sight test.
 */
final class VoidGazeIntro {

    private VoidGazeIntro() {
    }

    static CinematicScript script(GameContext ctx, VoidGazeGame game) {
        Scene scene = new Scene(ctx);
        Vec3 eye = game.eye;
        Vec3[] spots = findSpots(ctx, game);
        Vec3 exposed = spots[0];
        Vec3 hidden = spots[1];
        Vec3 hiddenStart = spots[2];
        double toExposed = GazeMath.angleTo(eye, exposed);
        Actor[] actors = new Actor[2];
        int open = 30;
        int taken = 62;
        int turn = 78;
        int crack = 116;

        // behind the exposed player looking up at the Eye; then a slow pan across to the hidden one
        Vec3 behindExposed = clearShot(ctx, exposed, exposed.subtract(eye), 5.0, 2.2);
        Vec3 behindHidden = clearShot(ctx, hidden, hidden.subtract(eye), 4.5, 2.0);
        scene.camera(0, behindExposed, eye)
                .camera(open, behindExposed.add(0, -0.3, 0), eye.add(exposed.subtract(eye).multiply(0.3)))
                .camera(taken, behindExposed.add(0, -0.2, 0), exposed.add(0, 1, 0))
                .cut(turn, behindHidden, hidden.add(0, 1.2, 0))
                .camera(crack + 40, behindHidden.add(0, 0.3, 0), hidden.add(eye.subtract(hidden).multiply(0.12)).add(0, 1, 0));
        scene.cue(0, stage -> {
            actors[0] = Actor.spawn(stage, scene.loc(exposed), Component.text("Player"));
            actors[1] = Actor.spawn(stage, scene.loc(hiddenStart), Component.text("Player"));
            actors[0].face(scene.loc(eye));
            game.animateEye(toExposed, 0.12f, 1);
        });
        scene.caption(2, "intro-1", 34);
        scene.during(6, open - 2, 8, (stage, t) -> ctx.sounds().playAt(stage.audience(), "gaze.heartbeat", scene.loc(eye)));
        scene.cue(open, stage -> {
            game.animateEye(toExposed, 1f, 6);
            ctx.sounds().playAt(stage.audience(), "gaze.open", scene.loc(eye));
            ctx.fx().important(Particle.FLASH, scene.loc(eye), 1, 0, 0, VoidGazeGame.VOID);
            for (Player p : stage.audience()) {
                p.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 24, 0,
                        false, false, false));
            }
        });
        scene.during(open + 4, taken, 3, (stage, t) -> ctx.fx().line(scene.loc(eye), scene.loc(exposed.add(0, 1, 0)), 0.7,
                Particle.DUST, SessionFx.dust(VoidGazeGame.VOID, 1.5f), true));
        scene.caption(open + 6, "intro-2", 36);
        scene.cue(open + 10, stage -> actors[0].glow(VoidGazeGame.VOID));
        scene.cue(taken, stage -> {
            ctx.sounds().playAt(stage.audience(), "gaze.caught", actors[0].location());
            ctx.fx().important(Particle.REVERSE_PORTAL, actors[0].location().add(0, 1, 0), 30, 0.4, 0.05, null);
            actors[0].remove();
        });
        scene.beat(taken, "the exposed player is taken");
        // meanwhile the second player has slipped behind cover; the Eye turns, its beam stops at the cover
        scene.cue(open, stage -> actors[1].moveTo(scene.loc(hidden), 26));
        scene.cue(turn, stage -> game.animateEye(GazeMath.angleTo(eye, hidden), 1f, 10));
        scene.during(turn + 8, crack - 6, 3, (stage, t) -> {
            Vec3 dir = hidden.add(0, 1, 0).subtract(eye);
            Vec3 stop = eye;
            for (double d = 0; d < dir.length() - 0.5; d += 0.5) {
                Vec3 p = eye.add(dir.normalize().multiply(d));
                if (ctx.world().getBlockAt((int) Math.floor(p.x()), (int) Math.floor(p.y()), (int) Math.floor(p.z()))
                        .getType().isOccluding()) {
                    break;
                }
                stop = p;
            }
            ctx.fx().line(scene.loc(eye), scene.loc(stop), 0.7, Particle.DUST, SessionFx.dust(VoidGazeGame.VOID, 1.4f), true);
        });
        scene.cue(turn + 20, stage -> IntroKit.correct(ctx, actors[1]));
        scene.caption(turn + 4, "intro-3", 36);
        scene.beat(turn + 20, "cover blocks the Eye");
        // ...but cover does not last: it trembles, cracks and flickers
        scene.during(crack - 4, crack + 34, 4, (stage, t) -> {
            Vec3 cover = hidden.add(eye.subtract(hidden).multiply(1, 0, 1).normalize().multiply(1.2)).add(0, 0.8, 0);
            Location at = scene.loc(cover);
            BlockData data = ctx.world().getBlockAt(at).getBlockData();
            if (!data.getMaterial().isAir()) {
                ctx.fx().important(Particle.BLOCK_CRUMBLE, at, 6, 0.4, 0, data);
            }
            if (t % 8 == 0) {
                ctx.sounds().playAt(stage.audience(), "gaze.cover-tremble", at);
            }
        });
        scene.cue(crack + 14, stage -> {
            Vec3 cover = hidden.add(eye.subtract(hidden).multiply(1, 0, 1).normalize().multiply(1.2)).add(0, 0.5, 0);
            Location at = scene.loc(cover);
            stage.scene(ctx.entities().block(new Location(ctx.world(), at.getBlockX() + 0.5, at.getBlockY(),
                    at.getBlockZ() + 0.5), Material.PURPLE_STAINED_GLASS.createBlockData(),
                    VoidGazeGame.crackOverlay(1.04f), d -> {
                        d.setBrightness(new Display.Brightness(12, 12));
                        d.setGlowing(true);
                        d.setGlowColorOverride(VoidGazeGame.VOID);
                    }));
            ctx.sounds().playAt(stage.audience(), "gaze.cover-crack", at);
        });
        scene.caption(crack, "intro-4", 40);
        scene.beat(crack, "camped cover starts to crack");
        scene.cue(crack + 36, stage -> game.animateEye(toExposed, 0.12f, 10));
        return scene.finish(crack + 40);
    }

    /**
     * An exposed spot, a hidden spot (behind something solid from the Eye) and a start point near the
     * hidden spot, searched on the real arena floor; falls back to fixed offsets.
     */
    static Vec3[] findSpots(GameContext ctx, VoidGazeGame game) {
        Location c = ctx.center();
        double r = Math.max(5, ctx.arena().innerRadius() * 0.8);
        Vec3 exposed = null;
        Vec3 hidden = null;
        for (int i = 0; i < 64 && (exposed == null || hidden == null); i++) {
            double a = i * 2.39996;
            double d = r * (0.35 + 0.6 * ((i * 37) % 64) / 64.0);
            Vec3 p = new Vec3(c.getBlockX() + 0.5 + Math.cos(a) * d, c.getY(), c.getBlockZ() + 0.5 + Math.sin(a) * d);
            if (!standable(ctx, p)) {
                continue;
            }
            boolean visible = game.sight.clear(game.eye, p.add(0, 1.6, 0)) && game.sight.clear(game.eye, p.add(0, 0.9, 0));
            if (visible && exposed == null) {
                exposed = p;
            } else if (!visible && hidden == null && !game.sight.clear(game.eye, p.add(0, 1.6, 0))
                    && !game.sight.clear(game.eye, p.add(0, 0.9, 0))) {
                hidden = p;
            }
        }
        Vec3 centre = new Vec3(c.getX(), c.getY(), c.getZ());
        if (exposed == null) {
            exposed = centre.add(3, 0, 0);
        }
        if (hidden == null) {
            hidden = centre.add(-6, 0, 0);
        }
        Vec3 away = hidden.subtract(game.eye);
        Vec3 flat = new Vec3(away.x(), 0, away.z());
        Vec3 start = flat.lengthSquared() < 1.0E-6 ? hidden.add(2, 0, 0) : hidden.add(flat.normalize().multiply(-2.5));
        if (!standable(ctx, start)) {
            start = hidden.add(2, 0, 0);
        }
        return new Vec3[] {exposed, hidden, start};
    }

    private static boolean standable(GameContext ctx, Vec3 p) {
        int x = (int) Math.floor(p.x());
        int y = (int) Math.floor(p.y());
        int z = (int) Math.floor(p.z());
        return ctx.world().getBlockAt(x, y - 1, z).getType().isSolid()
                && !ctx.world().getBlockAt(x, y, z).getType().isSolid()
                && !ctx.world().getBlockAt(x, y + 1, z).getType().isSolid();
    }

    /**
     * The camera spot behind {@code subject}, as far back as {@code distance} with a clear line to the subject: the
     * cover these shots look past stands close behind the players on some maps, and a camera behind it shows the wall.
     */
    static Vec3 clearShot(GameContext ctx, Vec3 subject, Vec3 away, double distance, double height) {
        Vec3 back = away.multiply(1, 0, 1).normalize();
        Vec3 chest = subject.add(0, 1.2, 0);
        Vec3 best = subject.add(back.multiply(1.5)).add(0, height, 0);
        for (double d = 1.5; d <= distance; d += 0.5) {
            Vec3 spot = subject.add(back.multiply(d)).add(0, height, 0);
            if (blocked(ctx, chest, spot.add(back.multiply(0.5)))) {
                break;
            }
            best = spot;
        }
        return best;
    }

    private static boolean blocked(GameContext ctx, Vec3 from, Vec3 to) {
        Vec3 d = to.subtract(from);
        int steps = (int) Math.ceil(d.length() / 0.25);
        for (int i = 1; i <= steps; i++) {
            Vec3 p = from.add(d.multiply((double) i / steps));
            if (ctx.world().getBlockAt((int) Math.floor(p.x()), (int) Math.floor(p.y()), (int) Math.floor(p.z())).getType().isOccluding()) {
                return true;
            }
        }
        return false;
    }
}
