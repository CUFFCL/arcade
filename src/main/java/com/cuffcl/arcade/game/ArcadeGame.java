package com.cuffcl.arcade.game;

import com.cuffcl.arcade.arena.ArenaPoint;
import com.cuffcl.arcade.cinematic.CinematicScript;
import com.cuffcl.arcade.cinematic.IntroCinematics;
import com.cuffcl.arcade.fx.SessionFx;
import com.cuffcl.arcade.fx.SoundIds;
import com.cuffcl.arcade.util.MathUtil;
import com.cuffcl.arcade.util.Vec3;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;

/**
 * Base class of every minigame. The session drives the lifecycle and only forwards input events
 * of alive participants while the game is running, so implementations never need to check
 * whether a player belongs to them.
 */
public abstract class ArcadeGame {

    protected final GameContext ctx;

    protected ArcadeGame(GameContext ctx) {
        this.ctx = ctx;
    }

    // ------------------------------------------------------------------ lifecycle

    /** Called while preparing. Declare block regions to protect and precompute data here. */
    public void prepare() {
    }

    /**
     * Spawn location for a player. The default spreads players over the arena spawn points or,
     * when none are configured, over a ring around the centre facing inwards.
     */
    public Location spawnLocation(Player player, int index, int total) {
        List<ArenaPoint> spawns = ctx.arena().spawns();
        if (!spawns.isEmpty()) {
            return spawns.get(index % spawns.size()).toLocation(ctx.world());
        }
        Location center = ctx.center();
        double radius = Math.min(ctx.arena().innerRadius() * 0.6, 4 + total * 0.35);
        double angle = MathUtil.TAU * index / Math.max(1, total);
        Location loc = center.clone().add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius);
        loc.setYaw((float) MathUtil.yawTowards(
                new Vec3(loc.getX(), 0, loc.getZ()),
                new Vec3(center.getX(), 0, center.getZ())));
        loc.setPitch(0f);
        return loc;
    }

    /** All players are in the arena and loaded; called before the cinematic. */
    public void onArenaReady() {
    }

    /** Intro cinematic. The default is a slow orbit around the arena centre. */
    public CinematicScript introCinematic() {
        return IntroCinematics.orbit(ctx, IntroCinematics.OrbitSpec.defaults());
    }

    /** Called once per countdown second (5..1). */
    public void onCountdown(int secondsLeft) {
    }

    /** GO. Gameplay starts on this tick. */
    public abstract void start();

    /** Called every tick while running or in overtime. */
    public abstract void tick();

    /** Signature overtime behaviour. Called once when the session enters overtime. */
    public void onOvertime() {
    }

    /** Return true when the game shows its own overtime banner instead of the generic one. */
    public boolean showsOwnOvertimeBanner() {
        return false;
    }

    /** Whether overtime starts automatically after the configured time. */
    public boolean usesTimedOvertime() {
        return true;
    }

    /** Whether the match is over. Default: one or zero players alive. */
    public boolean isFinished() {
        return lastPlayerStanding();
    }

    /** One player left (none in a solo test session, which runs until the tester leaves or the time cap). */
    protected boolean lastPlayerStanding() {
        return ctx.aliveCount() <= (ctx.soloPractice() ? 0 : 1);
    }

    /**
     * Higher scores win ties, e.g. when the last players are eliminated on the same tick or the
     * time limit is reached.
     */
    public double tieBreakScore(UUID playerId) {
        return 0;
    }

    /** Ranking of alive players when the hard time limit ends the match. */
    public List<UUID> timeoutRanking() {
        List<UUID> ids = new ArrayList<>();
        for (Player p : ctx.alive()) {
            ids.add(p.getUniqueId());
        }
        ids.sort(Comparator.comparingDouble((UUID id) -> tieBreakScore(id)).reversed());
        return ids;
    }

    /** Called after a player was marked eliminated (already a spectator). */
    public void onEliminated(Player player) {
    }

    /** Called when an alive participant leaves the match (quit, kicked, teleported away). */
    public void onLeave(UUID playerId) {
    }

    /** Signature elimination effect at the location the player was eliminated. */
    public void eliminationEffect(Player player, Location at) {
        ctx.fx().critical(Particle.POOF, at.clone().add(0, 1, 0), 20, 0.4, 0.05, null);
        ctx.fx().cosmetic(Particle.DUST, at.clone().add(0, 1, 0), 16, 0.5, 0,
                SessionFx.dust(Color.fromRGB(220, 40, 40), 1.4f));
        ctx.sounds().playAt(ctx.viewers(), SoundIds.ELIMINATION, at);
    }

    /** Signature victory effect around the winner. */
    public void victoryEffect(Player winner) {
        Location at = winner.getLocation().add(0, 1, 0);
        ctx.fx().cosmetic(Particle.TOTEM_OF_UNDYING, at, 60, 0.6, 0.4, null);
        ctx.fx().critical(Particle.FIREWORK, at, 30, 0.6, 0.15, null);
    }

    /** Sidebar lines (MiniMessage components). */
    public List<Component> sidebar() {
        return List.of();
    }

    /** Per-player action bar refreshed a few times per second, or {@code null}. */
    public Component actionBar(Player player) {
        return null;
    }

    /** Releases game owned state. Entities, tasks and blocks are cleaned by the session. */
    public void cleanup() {
    }

    // ------------------------------------------------------------------ input (alive players only)

    public void onMove(Player player, Location from, Location to) {
    }

    public void onJump(Player player) {
    }

    /**
     * The client's movement keys changed (Paper's input packet): {@code jump} is SPACE held down,
     * {@code sneak} SHIFT. Arrives whether the player is on the ground or in the air.
     */
    public void onInput(Player player, boolean jump, boolean sneak) {
    }

    public void onSneak(Player player, boolean sneaking) {
    }

    public void onSprint(Player player, boolean sprinting) {
    }

    /** Left click / arm swing, including attacks. */
    public void onSwing(Player player) {
    }

    /** Right click in air or on a block. */
    public void onRightClick(Player player) {
    }

    public void onHotbar(Player player, int previousSlot, int newSlot) {
    }

    /** Melee hit between two alive participants. Damage is always cancelled by the session. */
    public void onAttack(Player attacker, Player victim) {
    }

    /** Double-tap jump while flight is allowed. Return true when handled. */
    public boolean onToggleFlight(Player player) {
        return false;
    }

    /**
     * Whether this player may currently have "allow flight" set, which games use only as a
     * double-jump trigger (the flight toggle is always cancelled). The session enforces the result
     * every tick for alive participants: nobody flies or glides in an arena, whatever another
     * plugin or a previous state left behind, and the ability is gone as soon as it is used up.
     */
    public boolean grantsFlight(Player player) {
        return false;
    }

    /** The player fell below the arena. Default: eliminated. */
    public void onFallOut(Player player) {
        ctx.eliminate(player, "fell");
    }
}
