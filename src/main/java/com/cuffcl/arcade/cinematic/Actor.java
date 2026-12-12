package com.cuffcl.arcade.cinematic;

import com.cuffcl.arcade.game.GameContext;
import com.cuffcl.arcade.util.MathUtil;
import com.destroystokyo.paper.profile.PlayerProfile;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import java.util.ArrayDeque;
import java.util.Deque;
import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/**
 * An example player in an intro cinematic: a mannequin (player model, no AI, no gravity, invisible
 * to everyone outside the session) driven by queued moves. Every move is a short tween that the
 * cinematic advances once per tick, so all actors share the cinematic's single timeline.
 *
 * <p>If the server cannot spawn a mannequin (entity budget, older server) the actor is a no-op and
 * the scene still reads from its props, sounds and text.
 */
public final class Actor {

    /** One queued movement: from where the actor is when it starts to {@code to}, with an arc. */
    private record Move(Location to, int ticks, double arc, boolean vanish) { }

    private final Mannequin body;
    private GameContext ctx;
    private final Deque<Move> queue = new ArrayDeque<>();
    private Location position;
    private Location from;
    private Move current;
    private int progress;

    Actor(Mannequin body, Location at) {
        this.body = body;
        this.position = at.clone();
    }

    /**
     * Spawns an actor for the stage, or a no-op actor if the mannequin cannot be spawned. The actor is
     * played by one of the match's players, picked at random and never twice in one intro: it wears
     * their skin and their name. Once every player has a part, actors keep the plain look and {@code label}.
     */
    public static Actor spawn(CinematicStage stage, Location at, Component label) {
        at = ground(at);
        Player cast = stage.nextCast();
        Mannequin m = stage.ctx().entities().spawnEntity(at, Mannequin.class, e -> {
            e.setGravity(false);
            e.setInvulnerable(true);
            e.setSilent(true);
            e.setAI(false);
            e.setCollidable(false);
            e.setImmovable(true);
            e.setDescription(label == null ? Component.empty() : label);
            if (cast != null) {
                dress(e, cast);
            }
        });
        Actor actor = new Actor(m, at);
        actor.ctx = stage.ctx();
        stage.track(actor);
        return actor;
    }

    /**
     * The mannequin looks like {@code player}: their name, and their skin when the server has it
     * ({@link SkinLookup}). Without it only the name is sent, which a client may resolve itself.
     */
    static void dress(Mannequin mannequin, Player player) {
        mannequin.setDescription(Component.text(player.getName()));
        try {
            PlayerProfile skin = SkinLookup.skinOf(player);
            mannequin.setProfile(skin != null ? ResolvableProfile.resolvableProfile(skin)
                    : ResolvableProfile.resolvableProfile().name(player.getName()).build());
        } catch (RuntimeException | LinkageError ex) {
            // a server (or test server) without player-profile mannequins: the plain look stays
        }
    }

    /**
     * The standing spot nearest to {@code at}: solid ground below, room for the body above,
     * searched up to two blocks above and three below. Unchanged if there is none.
     */
    public static Location ground(Location at) {
        if (at.getWorld() == null) {
            return at;
        }
        int x = at.getBlockX();
        int z = at.getBlockZ();
        int y0 = at.getBlockY();
        for (int dy : new int[] {0, 1, -1, 2, -2, -3}) {
            int y = y0 + dy;
            if (at.getWorld().getBlockAt(x, y - 1, z).getType().isSolid()
                    && !at.getWorld().getBlockAt(x, y, z).getType().isSolid()
                    && !at.getWorld().getBlockAt(x, y + 1, z).getType().isSolid()) {
                Location out = at.clone();
                out.setY(y);
                return out;
            }
        }
        return at;
    }

    public boolean present() {
        return body != null && body.isValid();
    }

    public Location location() {
        return position.clone();
    }

    /** Walks in a straight line to {@code to} (on the ground there) over {@code ticks}, facing the way it walks. */
    public Actor moveTo(Location to, int ticks) {
        queue.add(new Move(ground(to), Math.max(1, ticks), 0, false));
        return this;
    }

    /** Jumps to {@code to} in an arc of the given height. */
    public Actor jumpTo(Location to, double height, int ticks) {
        queue.add(new Move(to.clone(), Math.max(1, ticks), height, false));
        return this;
    }

    /**
     * Knocked away in an arc to {@code to}, then gone in a puff when it lands: an eliminated example
     * player never lingers or floats where it was thrown.
     */
    public Actor knockAway(Location to, double height, int ticks) {
        queue.add(new Move(to.clone(), Math.max(1, ticks), height, true));
        return this;
    }

    /**
     * Drops to {@code to} the way a body falls: slowly at first, then faster (no arc, no float), for
     * a floor that disappears under the actor.
     */
    public Actor fallTo(Location to, int ticks) {
        queue.add(new Move(to.clone(), Math.max(1, ticks), FALL, false));
        return this;
    }

    /** Marks a move as a fall (gravity easing instead of an arc). */
    private static final double FALL = -1;

    /** Jumps on the spot. */
    public Actor hop(double height, int ticks) {
        return jumpTo(position, height, ticks);
    }

    /** Waits before the next queued move. */
    public Actor pause(int ticks) {
        queue.add(new Move(null, Math.max(1, ticks), 0, false));
        return this;
    }

    public void face(Location target) {
        double yaw = Math.toDegrees(Math.atan2(-(target.getX() - position.getX()), target.getZ() - position.getZ()));
        position.setYaw((float) yaw);
        if (present()) {
            body.setRotation((float) yaw, 0f);
        }
    }

    public void swing() {
        if (present()) {
            body.swingMainHand();
        }
    }

    public void crouch(boolean crouching) {
        if (present()) {
            body.setPose(crouching ? Pose.SNEAKING : Pose.STANDING, true);
        }
    }

    public void hold(ItemStack item) {
        if (present() && body.getEquipment() != null) {
            body.getEquipment().setItem(EquipmentSlot.HAND, item);
        }
    }

    public void head(ItemStack item) {
        if (present() && body.getEquipment() != null) {
            body.getEquipment().setItem(EquipmentSlot.HEAD, item);
        }
    }

    public void glow(Color color) {
        if (present()) {
            body.setGlowing(color != null);
        }
    }

    public void remove() {
        queue.clear();
        current = null;
        if (present()) {
            body.remove();
        }
    }

    boolean idle() {
        return current == null && queue.isEmpty();
    }

    /** Advances the current move by one tick (called by the cinematic, once per tick). */
    public void advance() {
        if (current == null) {
            current = queue.poll();
            if (current == null) {
                return;
            }
            from = position.clone();
            progress = 0;
        }
        progress++;
        double t = Math.min(1.0, progress / (double) current.ticks());
        if (current.to() != null) {
            Location to = current.to();
            double x = MathUtil.lerp(from.getX(), to.getX(), t);
            double y = current.arc() == FALL ? MathUtil.lerp(from.getY(), to.getY(), t * t)
                    : MathUtil.lerp(from.getY(), to.getY(), t) + current.arc() * 4 * t * (1 - t);
            double z = MathUtil.lerp(from.getZ(), to.getZ(), t);
            double dx = to.getX() - from.getX();
            double dz = to.getZ() - from.getZ();
            float yaw = dx * dx + dz * dz > 0.01
                    ? (float) Math.toDegrees(Math.atan2(-dx, dz)) : position.getYaw();
            position = new Location(position.getWorld(), x, y, z, yaw, 0f);
            if (present()) {
                body.teleport(position);
            }
        }
        if (progress >= current.ticks()) {
            boolean vanish = current.vanish();
            current = null;
            if (vanish && present()) {
                if (ctx != null) {
                    ctx.fx().cosmetic(Particle.POOF, position.clone().add(0, 0.8, 0), 8, 0.3, 0.02, null);
                }
                remove();
            }
        }
    }
}
