package com.cuffcl.arcade.cinematic;

import com.cuffcl.arcade.game.GameContext;
import com.cuffcl.arcade.util.Vec3;
import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Small building blocks the game intros share: gliding props, verdict marks, floating labels. */
public final class IntroKit {

    private IntroKit() {
    }

    /**
     * Moves a display from {@code from} to {@code to} between two scene ticks, one teleport per tick
     * (with one tick of client interpolation). {@code arc} lifts the middle of the path.
     */
    public static void glide(Scene scene, Display[] prop, int start, int end, Vec3 from, Vec3 to, double arc) {
        int span = Math.max(1, end - start);
        scene.during(start, end, 1, (stage, t) -> {
            Display d = prop[0];
            if (d == null || !d.isValid()) {
                return;
            }
            double p = (t - start) / (double) span;
            Vec3 at = from.add(to.subtract(from).multiply(p)).add(0, arc * 4 * p * (1 - p), 0);
            d.teleport(new Location(d.getWorld(), at.x(), at.y(), at.z()));
        });
    }

    /** A green tick above an actor: they did the right thing. */
    public static void correct(GameContext ctx, Actor actor) {
        Location at = actor.location().add(0, 2.4, 0);
        ctx.fx().important(Particle.HAPPY_VILLAGER, at, 10, 0.3, 0.0, null);
        ctx.fx().important(Particle.DUST, at, 6, 0.15, 0.0, new Particle.DustOptions(Color.LIME, 1.4f));
    }

    /** A red burst above an actor: wrong. */
    public static void wrong(GameContext ctx, Actor actor) {
        Location at = actor.location().add(0, 2.4, 0);
        ctx.fx().important(Particle.DUST, at, 14, 0.25, 0.0, new Particle.DustOptions(Color.RED, 1.6f));
        ctx.fx().important(Particle.ANGRY_VILLAGER, at, 2, 0.2, 0.0, null);
    }

    /** A floating label (scene object) above a point. */
    public static TextDisplay label(CinematicStage stage, Location at, Component text, float scale) {
        return stage.scene(stage.ctx().entities().text(at, text, d -> d.setTransformation(
                new Transformation(new Vector3f(), new Quaternionf(),
                        new Vector3f(scale, scale, scale), new Quaternionf()))));
    }

    /** The point on the line from the centre towards {@code degrees}, at {@code radius}, on the floor. */
    public static Vec3 floor(Scene scene, double degrees, double radius) {
        return scene.around(degrees, radius, 0);
    }
}
