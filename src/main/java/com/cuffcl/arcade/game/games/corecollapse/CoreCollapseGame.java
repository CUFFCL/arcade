package com.cuffcl.arcade.game.games.corecollapse;

import com.cuffcl.arcade.animation.Effects;
import com.cuffcl.arcade.animation.Transforms;
import com.cuffcl.arcade.arena.ArenaFeature;
import com.cuffcl.arcade.arena.ArenaRequirements;
import com.cuffcl.arcade.cinematic.CinematicScript;
import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.fx.SessionFx;
import com.cuffcl.arcade.fx.SoundIds;
import com.cuffcl.arcade.game.ArcadeGame;
import com.cuffcl.arcade.game.GameContext;
import com.cuffcl.arcade.game.GameDefinition;
import com.cuffcl.arcade.session.SessionHud;
import com.cuffcl.arcade.util.MathUtil;
import com.cuffcl.arcade.util.Ticks;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** CORE COLLAPSE: jump over the shockwaves the unstable core keeps releasing. */
public final class CoreCollapseGame extends ArcadeGame {

    public static final String ID = "core_collapse";
    private static final double PLAYER_RADIUS = 0.3;
    /**
     * A display update is drawn by the client one tick after the server sends it, so hits are tested
     * against the ring the player actually sees (ping is compensated on top of this).
     */
    static final int VISUAL_DELAY_TICKS = 1;
    static final Color PURPLE = Color.fromRGB(190, 70, 255);

    /** A live wave and the display segments drawing it. */
    private record LiveWave(Shockwave wave, List<BlockDisplay> segments) { }

    private final CoreTuning tuning;
    final double floorRadius;
    private final List<LiveWave> waves = new ArrayList<>();
    private BlockDisplay core;
    private ShockwavePatterns.Pattern lastPattern;
    private long nextChargeAt;
    private long launchAt = -1;
    private ShockwavePatterns.Pattern pending;
    private int wavesSurvived;
    private int pendingSpawns;

    public CoreCollapseGame(GameContext ctx) {
        super(ctx);
        this.tuning = ctx.tuning(CoreTuning.class);
        this.floorRadius = ctx.arena().option("floor-radius", ctx.arena().innerRadius());
    }

    public static GameDefinition definition() {
        return GameDefinition.builder(ID)
                .name("Core Collapse")
                .color("#be46ff")
                .icon(Material.AMETHYST_CLUSTER)
                .tagline("Jump the shockwaves.")
                .howToPlay("The core releases shockwaves", "Jump over every ring", "Watch for double and inward waves")
                .typicalSeconds(180)
                .players(2, 50)
                .overtimeAfter(150)
                .weight(15)
                .arena(ArenaRequirements.builder()
                        .feature(ArenaFeature.number("floor-radius", 5, 60, "Floor radius",
                                "Optional: radius of the round floor around the core (default: fits the bounds)."))
                        .build())
                .tuning(CoreTuning::load)
                .factory(CoreCollapseGame::new)
                .build();
    }

    Location coreLocation() {
        return ctx.center().add(0, 1.6, 0);
    }

    @Override
    public Location spawnLocation(Player player, int index, int total) {
        if (!ctx.arena().spawns().isEmpty()) {
            return super.spawnLocation(player, index, total);
        }
        double angle = MathUtil.TAU * index / Math.max(1, total);
        double r = MathUtil.lerp(tuning.coreRadius() + 2, floorRadius - 1.5, 0.5);
        Location loc = ctx.center().add(Math.cos(angle) * r, 0, Math.sin(angle) * r);
        loc.setYaw((float) Math.toDegrees(Math.atan2(Math.cos(angle), -Math.sin(angle))) + 180f);
        return loc;
    }

    @Override
    public void onArenaReady() {
        core = ctx.entities().block(coreLocation(), Material.AMETHYST_BLOCK.createBlockData(), Transforms.centered(2.6f), d -> {
            d.setBrightness(new Display.Brightness(15, 15));
            d.setGlowing(true);
            d.setGlowColorOverride(PURPLE);
        });
    }

    @Override
    public CinematicScript introCinematic() {
        return CoreCollapseIntro.script(ctx, this);
    }

    void pulseCore(float scale) {
        if (core != null && core.isValid()) {
            Transforms.animate(core, Transforms.centered(scale), 6);
            ctx.tasks().later(8, () -> Transforms.animate(core, Transforms.centered(2.6f), 10));
        }
    }

    // ------------------------------------------------------------------ flow

    @Override
    public void start() {
        nextChargeAt = 30;
    }

    private int stage() {
        long seconds = ctx.gameTicks() / Ticks.PER_SECOND;
        if (ctx.isOvertime() || seconds >= tuning.stageThreeSeconds()) {
            return 2;
        }
        return seconds >= tuning.stageTwoSeconds() ? 1 : 0;
    }

    private double speed() {
        return ctx.isOvertime() ? tuning.waveSpeed() * tuning.overtimeSpeedMultiplier() : tuning.waveSpeed();
    }

    private long intervalTicks() {
        if (ctx.isOvertime()) {
            return Math.round(tuning.overtimeIntervalSeconds() * Ticks.PER_SECOND);
        }
        double progress = MathUtil.clamp(ctx.gameTicks() / (tuning.stageThreeSeconds() * 20.0), 0, 1);
        return Math.round(MathUtil.lerp(tuning.intervalStartSeconds(), tuning.intervalMinSeconds(), progress) * 20);
    }

    @Override
    public void tick() {
        long now = ctx.gameTicks();
        if (launchAt < 0 && now >= nextChargeAt && waves.isEmpty() && pendingSpawns == 0) {
            charge(now);
        }
        if (launchAt >= 0 && now >= launchAt) {
            launch(now);
        }
        checkHits(now);
        Iterator<LiveWave> it = waves.iterator();
        while (it.hasNext()) {
            LiveWave live = it.next();
            if (live.wave().isFinished(now)) {
                live.segments().forEach(ctx.entities()::remove);
                it.remove();
                if (waves.isEmpty() && pendingSpawns == 0) {
                    wavesSurvived++;
                    nextChargeAt = now + Math.max(10, intervalTicks() - chargeTicks());
                }
            }
        }
        if (now % 40 == 0 && core != null && core.isValid()) {
            Transforms.animate(core, new Transformation(new Vector3f(-1.3f, -1.3f, -1.3f),
                    new Quaternionf().rotateY((float) (now / 40 % 4 * Math.PI / 2)),
                    new Vector3f(2.6f, 2.6f, 2.6f), new Quaternionf()), 40);
        }
    }

    private int chargeTicks() {
        return ctx.isOvertime() ? tuning.overtimeChargeTicks() : tuning.chargeTicks();
    }

    private void charge(long now) {
        pending = ShockwavePatterns.choose(stage(), lastPattern, ctx.random());
        lastPattern = pending;
        launchAt = now + chargeTicks();
        for (Player p : ctx.viewers()) {
            p.sendActionBar(ctx.message("instability"));
        }
        SessionHud.title(ctx.viewers(), Component.empty(), ctx.message("instability"), 0, chargeTicks(), 4);
        ctx.sounds().playAt(ctx.viewers(), "core.instability", coreLocation());
        pulseCore(3.3f);
        ctx.fx().critical(Particle.REVERSE_PORTAL, coreLocation(), 30, 0.8, 0.05, null);
    }

    private void launch(long now) {
        launchAt = -1;
        // the core contracts, flashes and fires: the moment the wave leaves is unmistakable
        pulseCore(1.8f);
        Location core = coreLocation();
        ctx.fx().important(Particle.FLASH, core, 1, 0, 0, PURPLE);
        ctx.fx().cosmetic(Particle.SONIC_BOOM, core, 1, 0, 0, null);
        long start = now + 2;
        List<Shockwave> built = ShockwavePatterns.build(pending, start, tuning.coreRadius(), floorRadius, speed(),
                tuning.waveHeight(), tuning.waveThickness());
        if (!ShockwavePatterns.isFair(built, tuning.coreRadius(), floorRadius)) {
            built = ShockwavePatterns.build(ShockwavePatterns.Pattern.SINGLE, start, tuning.coreRadius(), floorRadius,
                    speed(), tuning.waveHeight(), tuning.waveThickness());
        }
        if (built.isEmpty()) {
            ctx.broadcast(ctx.message("fake"));
            nextChargeAt = now + intervalTicks() / 2;
            return;
        }
        nextChargeAt = Long.MAX_VALUE;
        for (Shockwave wave : built) {
            long delay = Math.max(0, wave.startTick() - 2 - now);
            pendingSpawns++;
            ctx.tasks().later(delay, () -> {
                pendingSpawns--;
                spawnWave(wave);
            });
        }
    }

    /** QA only: the band the server tests for hits, drawn as two red rings (only the QA admin sees it). */
    private void drawHitbox(long now) {
        Location base = ctx.center().add(0, 0.15, 0);
        for (LiveWave live : waves) {
            Shockwave w = live.wave();
            long t = now - VISUAL_DELAY_TICKS;
            if (t < w.startTick() || t > w.endTick()) {
                continue;
            }
            double r = w.radiusAt(t);
            double half = w.thickness() / 2 + PLAYER_RADIUS;
            for (double edge : new double[] {r - half, r + half}) {
                if (edge > 0.2) {
                    ctx.fx().ring(base, edge, (int) Math.max(24, edge * 5), Particle.DUST,
                            SessionFx.dust(Color.RED, 0.7f), true);
                }
            }
        }
    }

    private void spawnWave(Shockwave wave) {
        int n = tuning.segments();
        List<BlockDisplay> segments = new ArrayList<>(n);
        Location at = ctx.center();
        float r0 = (float) wave.startRadius();
        float r1 = (float) wave.endRadius();
        float height = (float) tuning.waveHeight();
        float thickness = (float) tuning.waveThickness();
        for (int i = 0; i < n; i++) {
            float yaw = (float) (MathUtil.TAU * i / n);
            float width0 = (float) (MathUtil.TAU * Math.max(0.5, r0) / n * 1.08);
            BlockDisplay segment = ctx.entities().block(at, Material.MAGENTA_STAINED_GLASS.createBlockData(),
                    Transforms.arm(yaw, r0 - thickness / 2, thickness, height, width0, 0.02f), d -> {
                        d.setBrightness(new Display.Brightness(15, 15));
                        d.setGlowing(true);
                        d.setGlowColorOverride(PURPLE);
                    });
            if (segment != null) {
                segments.add(segment);
            }
        }
        int duration = (int) wave.durationTicks();
        ctx.tasks().later(2, () -> {
            for (int i = 0; i < segments.size(); i++) {
                float yaw = (float) (MathUtil.TAU * i / n);
                float width1 = (float) (MathUtil.TAU * Math.max(0.5, r1) / n * 1.08);
                Transforms.animate(segments.get(i), Transforms.arm(yaw, r1 - thickness / 2, thickness, height, width1, 0.02f),
                        duration);
            }
        });
        waves.add(new LiveWave(wave, segments));
        ctx.sounds().playAt(ctx.viewers(), "core.wave", coreLocation());
    }

    private void checkHits(long now) {
        if (waves.isEmpty()) {
            return;
        }
        Location center = ctx.center();
        double floorY = center.getY();
        if (ctx.qa() != null && now % 2 == 0) {
            drawHitbox(now);
        }
        for (Player p : ctx.alive()) {
            Location l = p.getLocation();
            double dx = l.getX() - center.getX();
            double dz = l.getZ() - center.getZ();
            double distance = Math.sqrt(dx * dx + dz * dz);
            double feet = l.getY() - floorY;
            int lag = ctx.compensationTicks(p) + VISUAL_DELAY_TICKS;
            for (LiveWave live : waves) {
                if (live.wave().hits(distance, feet, now, lag, PLAYER_RADIUS)) {
                    Vector push = new Vector(dx, 0, dz);
                    if (push.lengthSquared() > 1.0E-4) {
                        push.normalize();
                    }
                    push.multiply(live.wave().outward() ? 0.9 : -0.9).setY(0.7);
                    p.setVelocity(push);
                    ctx.eliminate(p, "shockwave");
                    break;
                }
            }
            if (distance < tuning.coreRadius() - 0.2 && feet < 3) {
                Vector out = new Vector(dx, 0, dz);
                if (out.lengthSquared() < 1.0E-4) {
                    out = new Vector(1, 0, 0);
                }
                p.setVelocity(out.normalize().multiply(0.6).setY(0.3));
            }
        }
    }

    @Override
    public boolean showsOwnOvertimeBanner() {
        return true;
    }

    @Override
    public void onOvertime() {
        SessionHud.title(ctx.viewers(), ctx.message("overtime-title"), ctx.message("overtime-subtitle"), 4, 40, 10);
        ctx.sounds().play(ctx.viewers(), "core.meltdown");
        ctx.sounds().play(ctx.viewers(), SoundIds.OVERTIME);
        if (core != null && core.isValid()) {
            core.setBlock(Material.CRYING_OBSIDIAN.createBlockData());
            Transforms.animate(core, Transforms.centered(3.4f), 20);
        }
        BlockDisplay beam = ctx.entities().block(coreLocation(), Material.PURPLE_STAINED_GLASS.createBlockData(),
                Transforms.box(0.6f, 0.1f, 0.6f), d -> {
                    d.setBrightness(new Display.Brightness(15, 15));
                    d.setGlowing(true);
                    d.setGlowColorOverride(PURPLE);
                });
        if (beam != null) {
            ctx.tasks().later(2, () -> Transforms.animate(beam, Transforms.box(0.6f, 40f, 0.6f), 20));
        }
    }

    @Override
    public double tieBreakScore(UUID playerId) {
        Player p = ctx.participant(playerId);
        if (p == null) {
            return 0;
        }
        return p.getLocation().getY();
    }

    @Override
    public void eliminationEffect(Player player, Location at) {
        ctx.fx().critical(Particle.SONIC_BOOM, at.clone().add(0, 1, 0), 1, 0, 0, null);
        ctx.sounds().playAt(ctx.viewers(), "core.hit", at);
    }

    @Override
    public void victoryEffect(Player winner) {
        Location at = winner.getLocation();
        BlockDisplay beam = ctx.entities().block(at, Material.WHITE_STAINED_GLASS.createBlockData(),
                Transforms.box(0.4f, 0.1f, 0.4f), d -> {
                    d.setBrightness(new Display.Brightness(15, 15));
                    d.setGlowing(true);
                    d.setGlowColorOverride(Color.WHITE);
                });
        if (beam != null) {
            ctx.tasks().later(2, () -> Transforms.animate(beam, Transforms.box(0.4f, 50f, 0.4f), 8));
        }
        Effects.beam(ctx, at, 25, PURPLE, false);
        ctx.sounds().playAt(ctx.viewers(), "core.wave", at, 1.4f);
        Effects.confetti(ctx, at.clone().add(0, 2, 0));
    }

    @Override
    public Component actionBar(Player player) {
        if (launchAt >= 0) {
            return ctx.message("instability");
        }
        return ctx.message("actionbar", Messages.ph("waves", wavesSurvived));
    }

    @Override
    public List<Component> sidebar() {
        return List.of(ctx.message("sidebar-waves", Messages.ph("waves", wavesSurvived)),
                ctx.message("sidebar-interval", Messages.ph("time", Ticks.formatTenths(intervalTicks()))));
    }
}
