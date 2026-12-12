package com.cuffcl.arcade.animation;

import com.cuffcl.arcade.fx.SessionFx;
import com.cuffcl.arcade.game.GameContext;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/** Reusable, budget-aware effect building blocks shared by the games' signature animations. */
public final class Effects {

    private Effects() {
    }

    /** Controlled explosion visual: no block damage, no real TNT. */
    public static void explosion(GameContext ctx, Location at, String soundId) {
        ctx.fx().critical(Particle.EXPLOSION, at, 2, 0.4, 0, null);
        ctx.fx().cosmetic(Particle.LARGE_SMOKE, at, 18, 0.6, 0.05, null);
        ctx.fx().cosmetic(Particle.FLAME, at, 14, 0.4, 0.08, null);
        if (soundId != null) {
            ctx.sounds().playAt(ctx.viewers(), soundId, at);
        }
    }

    /** Expanding ring of dust, e.g. a shockwave read-out. */
    public static void ring(GameContext ctx, Location center, double radius, Color color, boolean critical) {
        int points = (int) Math.max(12, Math.min(64, radius * 8));
        ctx.fx().ring(center, radius, points, Particle.DUST, SessionFx.dust(color, 1.3f), critical);
    }

    /** Vertical particle beam. */
    public static void beam(GameContext ctx, Location base, double height, Color color, boolean critical) {
        Location top = base.clone().add(0, height, 0);
        ctx.fx().line(base, top, 0.5, Particle.DUST, SessionFx.dust(color, 1.6f), critical);
    }

    /** Festive burst for victories. */
    public static void confetti(GameContext ctx, Location at) {
        ctx.fx().cosmetic(Particle.TOTEM_OF_UNDYING, at, 50, 0.8, 0.5, null);
        ctx.fx().cosmetic(Particle.FIREWORK, at, 30, 0.6, 0.2, null);
    }

    /** Gentle push away from a point, capped so nobody is launched out of an arena. */
    public static void knockback(Player player, Location from, double strength, double lift) {
        Vector dir = player.getLocation().toVector().subtract(from.toVector()).setY(0);
        if (dir.lengthSquared() < 1.0E-4) {
            dir = new Vector(Math.random() - 0.5, 0, Math.random() - 0.5);
        }
        dir.normalize().multiply(Math.min(1.2, strength)).setY(Math.min(0.8, lift));
        player.setVelocity(dir);
    }
}
