package com.cuffcl.arcade.game.games.balley;

import com.cuffcl.arcade.animation.Effects;
import com.cuffcl.arcade.animation.Transforms;
import com.cuffcl.arcade.arena.ArenaRequirements;
import com.cuffcl.arcade.cinematic.CinematicScript;
import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.fx.SessionFx;
import com.cuffcl.arcade.game.ArcadeGame;
import com.cuffcl.arcade.game.GameContext;
import com.cuffcl.arcade.game.GameDefinition;
import com.cuffcl.arcade.session.SessionHud;
import com.cuffcl.arcade.util.Cuboid;
import com.cuffcl.arcade.util.MathUtil;
import com.cuffcl.arcade.util.Vec3;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Vector;

/**
 * BALLEY: a ball chases one player at a time, through walls. Hit it back when it reaches you and it chases the
 * player nearest your aim; miss it and it blows you up. Last player standing wins. The rules live in
 * {@link BalleyField}; this class connects them to the server: positions in, displays, sounds and eliminations out.
 */
public final class BalleyGame extends ArcadeGame {

    public static final String ID = "balley";
    private static final double CHEST_HEIGHT = 1.1;
    /** How far past the arena's bounds a ball may roam before it is brought back to the middle. */
    private static final double ROAM_MARGIN = 8;

    private final BalleyTuning tuning;
    private BalleyField field;
    private final Map<Integer, BlockDisplay> visuals = new HashMap<>();
    /** One marker per ball over the head of the player it chases, for everyone. */
    private final Map<Integer, TextDisplay> markers = new HashMap<>();
    private final Map<UUID, Integer> deflectCount = new HashMap<>();
    /** Per ball slot: players who already had the big INCOMING warning from the ball in that slot. */
    private final Map<Integer, Set<UUID>> warned = new HashMap<>();
    /** Each ball's previous position, for a trail along the path it really flew. */
    private final Map<Integer, Vec3> lastPos = new HashMap<>();
    private BlockDisplay introBall;
    private boolean intro = true;

    public BalleyGame(GameContext ctx) {
        super(ctx);
        this.tuning = ctx.tuning(BalleyTuning.class);
    }

    public static GameDefinition definition() {
        return GameDefinition.builder(ID)
                .name("Balley")
                .color("#ff3b3b")
                .icon(Material.TNT)
                .tagline("Hit it back before it hits you.")
                .howToPlay("The ball chases one player at a time, even through walls",
                        "Swing when it reaches you: it then chases the player nearest your aim",
                        "Spamming swings locks you out briefly")
                .typicalSeconds(180)
                .players(3, 40)
                .overtimeAfter(150)
                .weight(20)
                .arena(ArenaRequirements.builder().build())
                .tuning(BalleyTuning::load)
                .factory(BalleyGame::new)
                .build();
    }

    /** The one flight height of every ball: chest high over the floor under the arena's centre. */
    Location ballSpawn() {
        Location center = ctx.center();
        int floor = center.getBlockY() - 1;
        int lowest = ctx.arena().bounds().minY();
        while (floor > lowest && !ctx.world().getBlockAt(center.getBlockX(), floor, center.getBlockZ()).getType().isSolid()) {
            floor--;
        }
        boolean found = ctx.world().getBlockAt(center.getBlockX(), floor, center.getBlockZ()).getType().isSolid();
        center.setY(found ? floor + 1 + CHEST_HEIGHT : center.getY() + CHEST_HEIGHT);
        return center;
    }

    /** How far from the middle a ball may get before it is brought back: the arena's diagonal plus a margin. */
    double roamDistance() {
        Cuboid b = ctx.arena().bounds();
        return Math.hypot(b.sizeX(), b.sizeZ()) / 2 + ROAM_MARGIN;
    }

    @Override
    public CinematicScript introCinematic() {
        return BalleyIntro.script(ctx, this);
    }

    @Override
    public void start() {
        field = new BalleyField(tuning, ctx.random(), vec(ballSpawn()), roamDistance());
        introBall = ctx.entities().block(ballSpawn(), Material.TNT.createBlockData(), Transforms.centered(1.2f),
                d -> d.setBrightness(new Display.Brightness(15, 15)));
        ctx.sounds().play(ctx.viewers(), "blast.spawn");
    }

    private static Vec3 vec(Location l) {
        return new Vec3(l.getX(), l.getY(), l.getZ());
    }

    private Location loc(Vec3 v) {
        return new Location(ctx.world(), v.x(), v.y(), v.z());
    }

    /** Chest positions of the players still in the match. */
    private Map<UUID, Vec3> chests() {
        Map<UUID, Vec3> out = new LinkedHashMap<>();
        for (Player p : ctx.alive()) {
            out.put(p.getUniqueId(), vec(p.getLocation()).add(0, CHEST_HEIGHT, 0));
        }
        return out;
    }

    @Override
    public void tick() {
        long now = ctx.gameTicks();
        if (intro) {
            tickIntro(now);
            return;
        }
        int alive = ctx.aliveCount();
        if (field.balls().size() == 1 && alive >= 3
                && (now >= tuning.secondBallSeconds() * 20L && alive >= tuning.secondBallMinPlayers() || ctx.isOvertime())) {
            field.addBall(now);
            ctx.broadcast(ctx.message("second-ball"));
        }
        // one ball among thirty players reaches each of them far too rarely
        if (field.balls().size() < ballsForLobby(alive, tuning.playersPerExtraBall())) {
            field.addBall(now);
            ctx.broadcast(ctx.message("second-ball"));
        }
        List<BalleyField.Event> events = field.tick(now, chests(), id -> {
            Player p = ctx.participant(id);
            return p == null ? 1 : 1 + ctx.compensationTicks(p);
        });
        for (BalleyField.Event event : events) {
            handle(event, now);
        }
        renderBalls(now);
        renderMarkers();
    }

    /** Balls a lobby of this size keeps in play: one, plus one for each full group of players beyond it. */
    public static int ballsForLobby(int alive, int playersPerExtraBall) {
        return playersPerExtraBall <= 0 ? 1 : 1 + Math.max(0, alive - 1) / playersPerExtraBall;
    }

    private void tickIntro(long now) {
        int total = tuning.introTicks();
        if (now % 20 == 0 && now < total) {
            int n = (int) ((total - now) / 20);
            SessionHud.title(ctx.viewers(), ctx.message("intro-count", Messages.ph("n", n)), Component.empty(), 0, 18, 2);
            ctx.sounds().play(ctx.viewers(), "blast.warning", 0.8f + 0.1f * (3 - n));
            if (introBall != null) {
                Transforms.animate(introBall, Transforms.centered(1.2f + 0.25f * (3 - n)), 18);
            }
        }
        if (now >= total) {
            intro = false;
            ctx.entities().remove(introBall);
            introBall = null;
            // a short subtitle below the crosshair: a full-screen title would hide the ball from its target
            SessionHud.title(ctx.viewers(), Component.empty(), ctx.message("deflect-title"), 0, 30, 6);
            Effects.ring(ctx, ballSpawn(), 3.0, Color.fromRGB(255, 80, 60), false);
            field.addBall(now);
        }
    }

    private void handle(BalleyField.Event event, long now) {
        Player player = event.player() == null ? null : ctx.participant(event.player());
        switch (event.type()) {
            case SPAWNED -> {
                warned.remove(event.ballId());
                lastPos.remove(event.ballId());
                BalleyField.Ball ball = field.balls().get(event.ballId());
                ctx.debugLog(String.format(Locale.ROOT, "BALLEY SPAWN ball=%d sequence=%d tick=%d speed=%.3f base=%.3f overtime=%s",
                        ball.id(), ball.sequence(), now, ball.speed(), tuning.baseSpeed(), field.overtime()));
            }
            case TARGETED -> announceTarget(event.ballId());
            case RETURNED -> {
                Location from = loc(event.at());
                ctx.fx().important(Particle.CLOUD, from, 10, 0.3, 0.05, null);
                Effects.ring(ctx, ballSpawn(), 1.6, Color.fromRGB(255, 80, 60), false);
                lastPos.remove(event.ballId());
                ctx.debugLog(String.format(Locale.ROOT, "BALLEY RETURNED ball=%d tick=%d from=%.2f,%.2f,%.2f",
                        event.ballId(), now, event.at().x(), event.at().y(), event.at().z()));
            }
            case BOOM -> {
                Location at = loc(event.at());
                Effects.explosion(ctx, at, "blast.boom");
                ctx.entities().remove(visuals.remove(event.ballId()));
                lastPos.remove(event.ballId());
                BalleyField.Ball ended = field.balls().get(event.ballId());
                ctx.debugLog(String.format(Locale.ROOT,
                        "BALLEY BOOM ball=%d sequence=%d tick=%d speed=%.3f deflections=%d at=%.2f,%.2f,%.2f victim=%s ball-to-victim=%.2f",
                        ended.id(), ended.sequence(), now, ended.speed(), ended.deflections(), event.at().x(), event.at().y(),
                        event.at().z(), player == null ? "-" : player.getName(),
                        player == null ? 0 : Math.sqrt(event.at().horizontalDistanceSquared(vec(player.getLocation())))));
                if (player != null && ctx.isAlive(player)) {
                    player.setVelocity(new Vector(0, 0.9, 0));
                    ctx.eliminate(player, "blasted");
                }
                refreshGlows();
            }
            default -> {
                // DEFLECTED and WHIFF come from swings and are handled there
            }
        }
    }

    /** Tells a newly chased player, and shows everyone who the ball is after. Every new chase passes through here. */
    private void announceTarget(int ballId) {
        BalleyField.Ball ball = field.balls().get(ballId);
        Player target = ball.target() == null ? null : ctx.participant(ball.target());
        ctx.debugLog(String.format(Locale.ROOT, "BALLEY TARGET ball=%d tick=%d at=%.2f,%.2f,%.2f target=%s", ballId,
                ctx.gameTicks(), ball.position().x(), ball.position().y(), ball.position().z(),
                target == null ? "-" : target.getName()));
        if (target == null) {
            refreshGlows();
            return;
        }
        if (warned.computeIfAbsent(ballId, k -> new HashSet<>()).add(target.getUniqueId())) {
            // the first time this ball comes for this player: a subtitle below the centre of the screen, where the
            // ball is coming from. After that the action bar arrow, the marker and the sound say it.
            SessionHud.title(target, Component.empty(), ctx.message("incoming-title"), 0, 18, 4);
        } else {
            target.sendActionBar(ctx.message("actionbar-targeted", Messages.ph("dir", direction(target, ball.position()))));
        }
        ctx.sounds().play(target, "blast.warning");
        // a lock-on ring at the feet of the new target, for everyone
        Effects.ring(ctx, target.getLocation().add(0, 0.1, 0), 0.9, Color.fromRGB(255, 50, 40), false);
        ctx.fx().important(Particle.DUST, target.getLocation().add(0, 2.3, 0), 6, 0.15, 0,
                SessionFx.dust(Color.fromRGB(255, 50, 40), 1.2f));
        refreshGlows();
    }

    private void refreshGlows() {
        Set<UUID> chased = new HashSet<>();
        for (BalleyField.Ball b : field.balls()) {
            if (b.active() && b.target() != null) {
                chased.add(b.target());
            }
        }
        for (Player p : ctx.alive()) {
            ctx.hud().glow(p, chased.contains(p.getUniqueId()) ? SessionHud.Glow.RED : SessionHud.Glow.NONE);
        }
    }

    /**
     * Draws each ball where the server has it. The display is moved every tick with one tick of client-side
     * interpolation, so it glides along the same path the hit detection uses.
     */
    private void renderBalls(long now) {
        for (BalleyField.Ball ball : field.balls()) {
            BlockDisplay display = visuals.get(ball.id());
            if (!ball.active()) {
                if (display != null) {
                    ctx.entities().remove(display);
                    visuals.remove(ball.id());
                }
                continue;
            }
            Location at = loc(ball.position());
            if (display == null || !display.isValid()) {
                display = ctx.entities().block(at, Material.TNT.createBlockData(), Transforms.centered(0.9f), d -> {
                    d.setTeleportDuration(1);
                    d.setBrightness(new Display.Brightness(15, 15));
                    d.setGlowing(true);
                    d.setGlowColorOverride(Color.fromRGB(255, 60, 40));
                });
                if (display == null) {
                    continue;
                }
                visuals.put(ball.id(), display);
            } else {
                display.teleport(at);
            }
            // a trail along the stretch the ball really flew this tick, so it always shows where it is heading
            Vec3 prev = lastPos.put(ball.id(), ball.position());
            for (Vec3 puff : trail(prev, ball.position())) {
                ctx.fx().cosmetic(Particle.DUST_COLOR_TRANSITION, loc(puff), 1, 0.02, 0,
                        new Particle.DustTransition(Color.fromRGB(255, 120, 40), Color.fromRGB(90, 90, 90), 1.3f));
            }
            if (now % 4 == 0) {
                ctx.fx().cosmetic(Particle.SMOKE, at, 1, 0.08, 0.01, null);
            }
            if (ball.inGrace() || now % 6 == 0) {
                ctx.fx().critical(Particle.DUST, at, 1, 0.05, 0, SessionFx.dust(Color.fromRGB(255, 40, 40), 1.4f));
            }
        }
    }

    /** Three puffs on the stretch the ball flew this tick; none when it did not move or was just placed. */
    public static List<Vec3> trail(Vec3 from, Vec3 to) {
        if (from == null || from.distanceSquared(to) <= 1.0E-6 || from.distanceSquared(to) >= 25) {
            return List.of();
        }
        List<Vec3> puffs = new ArrayList<>(3);
        for (int i = 1; i <= 3; i++) {
            puffs.add(Vec3.lerp(from, to, i / 3.0));
        }
        return puffs;
    }

    /** Keeps each ball's marker over the head of the player it chases (hidden while it chases nobody). */
    private void renderMarkers() {
        for (BalleyField.Ball ball : field.balls()) {
            TextDisplay marker = markers.get(ball.id());
            Player target = ball.active() && ball.target() != null ? ctx.participant(ball.target()) : null;
            if (target == null || !ctx.isAlive(target)) {
                if (marker != null) {
                    ctx.entities().remove(marker);
                    markers.remove(ball.id());
                }
                continue;
            }
            Location above = target.getLocation().add(0, 2.45, 0);
            if (marker == null || !marker.isValid()) {
                marker = ctx.entities().text(above, ctx.message("target-marker"), d -> {
                    d.setTeleportDuration(1);
                    d.setBrightness(new Display.Brightness(15, 15));
                    d.setSeeThrough(true);
                });
                if (marker == null) {
                    continue;
                }
                markers.put(ball.id(), marker);
            } else {
                marker.teleport(above);
            }
        }
    }

    @Override
    public void onSwing(Player player) {
        if (intro || field == null) {
            return;
        }
        Location eye = player.getEyeLocation();
        // straight up or down the view has no horizontal direction: the facing (yaw) is what the player means,
        // so the pitch is kept off the vertical. The ball only uses the horizontal part.
        Location aimed = eye.clone();
        aimed.setPitch(Math.max(-80f, Math.min(80f, eye.getPitch())));
        Vector dir = aimed.getDirection();
        long now = ctx.gameTicks();
        BalleyField.Event event = field.swing(player.getUniqueId(), vec(eye), new Vec3(dir.getX(), dir.getY(), dir.getZ()),
                now, chests());
        if (event == null) {
            return;
        }
        if (event.type() == BalleyField.Event.Type.WHIFF) {
            ctx.sounds().play(player, "blast.whiff");
            player.sendActionBar(ctx.message("whiff"));
            return;
        }
        BalleyField.Ball ball = field.balls().get(event.ballId());
        deflectCount.merge(player.getUniqueId(), 1, Integer::sum);
        if (ctx.debugLogging()) {
            Vector look = eye.getDirection();
            Player next = ball.target() == null ? null : ctx.participant(ball.target());
            double lookYaw = Math.atan2(look.getZ(), look.getX());
            double launchYaw = Math.atan2(ball.heading().z(), ball.heading().x());
            ctx.debugLog(String.format(Locale.ROOT,
                    "BALLEY DEFLECT %s ball=%d sequence=%d tick=%d deflections=%d speed=%.3f launch-vs-look-yaw=%.1fdeg"
                            + " look-pitch=%.0f at=%.2f,%.2f,%.2f next=%s",
                    player.getName(), ball.id(), ball.sequence(), now, ball.deflections(), ball.speed(),
                    Math.abs(Math.toDegrees(MathUtil.wrapRadians(launchYaw - lookYaw))), -eye.getPitch(),
                    ball.position().x(), ball.position().y(), ball.position().z(), next == null ? "-" : next.getName()));
        }
        Location at = loc(ball.position());
        ctx.sounds().playAt(ctx.viewers(), "blast.deflect", at, 1.0f + Math.min(0.8f, ball.deflections() * 0.04f));
        ctx.sounds().playAt(ctx.viewers(), "blast.deflect_ring", at);
        ctx.sounds().play(player, "blast.deflect_confirm");
        if (ball.deflections() % 5 == 0) {
            ctx.sounds().playAt(ctx.viewers(), "blast.speed_up", at);
        }
        Effects.ring(ctx, at, 1.4, Color.fromRGB(255, 220, 120), false);
        // "I hit it": a burst and a short streak along the direction the ball now leaves in
        Vec3 v = ball.heading();
        Location streakEnd = at.clone().add(v.x() * 3.0, 0, v.z() * 3.0);
        ctx.fx().important(Particle.FLASH, at, 1, 0, 0, Color.fromRGB(255, 230, 160));
        ctx.fx().important(Particle.CRIT, at, 12, 0.25, 0.35, null);
        ctx.fx().line(at, streakEnd, 0.3, Particle.ELECTRIC_SPARK, null, false);
        // punch: the ball swells during the hit-stop, then whooshes off along the aim
        BlockDisplay shown = visuals.get(ball.id());
        if (shown != null) {
            Transforms.animate(shown, Transforms.centered(1.35f), 1);
            ctx.tasks().later(3, () -> Transforms.animate(shown, Transforms.centered(0.9f), 3));
        }
        ctx.tasks().later(1, () -> ctx.sounds().playAt(ctx.viewers(), "blast.whoosh", at));
        player.sendActionBar(ctx.message("deflected", Messages.ph("speed", String.format(Locale.ROOT, "%.1f",
                ball.speed() / tuning.baseSpeed()))));
        announceTarget(ball.id());
    }

    @Override
    public void onOvertime() {
        if (field != null) {
            field.setOvertime(true);
        }
    }

    @Override
    public void onEliminated(Player player) {
        if (field != null) {
            field.forget(player.getUniqueId());
        }
    }

    @Override
    public void onLeave(UUID playerId) {
        if (field != null) {
            field.forget(playerId);
        }
    }

    @Override
    public double tieBreakScore(UUID playerId) {
        return deflectCount.getOrDefault(playerId, 0);
    }

    @Override
    public void eliminationEffect(Player player, Location at) {
        ctx.fx().cosmetic(Particle.LARGE_SMOKE, at.clone().add(0, 1, 0), 16, 0.5, 0.05, null);
    }

    @Override
    public void victoryEffect(Player winner) {
        Location above = winner.getLocation().add(0, 3, 0);
        BlockDisplay frozen = ctx.entities().block(above, Material.TNT.createBlockData(), Transforms.centered(1.0f),
                d -> d.setBrightness(new Display.Brightness(15, 15)));
        for (int i = 0; i < 4; i++) {
            int pulse = i;
            ctx.tasks().later(i * 10L, () -> {
                Effects.ring(ctx, above, 1.0 + pulse * 0.8, Color.fromRGB(255, 200, 80), false);
                ctx.sounds().playAt(ctx.viewers(), "blast.deflect_ring", above, 1.0f + pulse * 0.15f);
            });
        }
        ctx.tasks().later(45, () -> {
            ctx.entities().remove(frozen);
            Effects.confetti(ctx, above);
        });
    }

    @Override
    public Component actionBar(Player player) {
        if (intro || field == null) {
            return null;
        }
        for (BalleyField.Ball ball : field.balls()) {
            if (ball.active() && player.getUniqueId().equals(ball.target())) {
                double dist = Math.sqrt(ball.position().distanceSquared(vec(player.getLocation()).add(0, CHEST_HEIGHT, 0)));
                return ctx.message(dist <= field.windowDistance(ball.speed()) ? "actionbar-now" : "actionbar-incoming",
                        Messages.ph("distance", String.format(Locale.ROOT, "%.1f", dist)),
                        Messages.ph("dir", direction(player, ball.position())));
            }
        }
        return ctx.message("actionbar-safe", Messages.ph("balls", field.activeBalls()),
                Messages.ph("deflects", deflectCount.getOrDefault(player.getUniqueId(), 0)));
    }

    @Override
    public List<Component> sidebar() {
        if (field == null) {
            return List.of();
        }
        double top = 0;
        for (BalleyField.Ball b : field.balls()) {
            top = Math.max(top, b.speed());
        }
        return List.of(ctx.message("sidebar-balls", Messages.ph("balls", field.activeBalls())),
                ctx.message("sidebar-speed", Messages.ph("speed", String.format(Locale.ROOT, "%.1f", top / tuning.baseSpeed()))));
    }

    BalleyField field() {
        return field;
    }

    /** An arrow pointing from the player's view towards the ball (8 directions; up arrow = ahead). */
    static String direction(Player player, Vec3 ball) {
        Location l = player.getLocation();
        return arrow(l.getYaw(), ball.x() - l.getX(), ball.z() - l.getZ());
    }

    /** {@code yaw} is Minecraft's (0 = south, 90 = west); dx/dz point from the player to the ball. */
    public static String arrow(float yaw, double dx, double dz) {
        double toBall = Math.toDegrees(Math.atan2(-dx, dz));
        double relative = ((toBall - yaw) % 360 + 540) % 360 - 180;
        String[] arrows = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};
        int index = (int) Math.round(relative / 45.0);
        return arrows[Math.floorMod(index, 8)];
    }
}
