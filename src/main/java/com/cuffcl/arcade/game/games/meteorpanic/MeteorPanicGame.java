package com.cuffcl.arcade.game.games.meteorpanic;

import com.cuffcl.arcade.animation.Effects;
import com.cuffcl.arcade.animation.Transforms;
import com.cuffcl.arcade.arena.ArenaRequirements;
import com.cuffcl.arcade.cinematic.CinematicScript;
import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.fx.SessionFx;
import com.cuffcl.arcade.fx.SoundIds;
import com.cuffcl.arcade.game.ArcadeGame;
import com.cuffcl.arcade.game.GameContext;
import com.cuffcl.arcade.game.GameDefinition;
import com.cuffcl.arcade.session.SessionHud;
import com.cuffcl.arcade.util.Cuboid;
import com.cuffcl.arcade.util.Ticks;
import com.cuffcl.arcade.util.Vec3;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** METEOR PANIC: read the impact markers and stay out of the craters. Last alive wins. */
public final class MeteorPanicGame extends ArcadeGame {

    public static final String ID = "meteor_panic";
    private static final int MAX_FLOOR_SAMPLES = 20_000;
    static final double SKY_HEIGHT = 28;

    /** A strike in flight with its visuals. */
    private static final class LiveStrike {
        final MeteorPlanner.Strike strike;
        final BlockDisplay marker;
        final TextDisplay label;
        BlockDisplay meteor;
        long lingerUntil = -1;
        /** Where the meteor comes in from (high above, a little to the side). */
        Vec3 from;
        Vec3 last;
        /** Where the rock was drawn a tick ago (the trail runs from there to where it is drawn now). */
        Vec3 drawn;

        boolean falling;

        LiveStrike(MeteorPlanner.Strike strike, BlockDisplay marker, TextDisplay label) {
            this.strike = strike;
            this.marker = marker;
            this.label = label;
        }
    }

    private final MeteorTuning tuning;
    private final List<Vec3> floor = new ArrayList<>();
    private final List<LiveStrike> strikes = new ArrayList<>();
    private final List<BlockDisplay> safeMarkers = new ArrayList<>();
    private List<Vec3> safeZones = List.of();
    private long nextWaveAt;
    private long extinctionAt = -1;
    private long nextExtinctionAt;
    private int extinctionZones;
    private int survivedStrikes;

    public MeteorPanicGame(GameContext ctx) {
        super(ctx);
        this.tuning = ctx.tuning(MeteorTuning.class);
        this.extinctionZones = tuning.extinctionSafeZones();
    }

    public static GameDefinition definition() {
        return GameDefinition.builder(ID)
                .name("Meteor Panic")
                .color("#ff7b00")
                .icon(Material.MAGMA_BLOCK)
                .tagline("Watch the sky. Read the ground.")
                .howToPlay("Red markers show where meteors land", "Get out before the countdown ends",
                        "Extinction: only the green zones are safe")
                .typicalSeconds(180)
                .players(2, 50)
                .overtimeAfter(160)
                .weight(15)
                .arena(ArenaRequirements.builder().build())
                .tuning(MeteorTuning::load)
                .factory(MeteorPanicGame::new)
                .build();
    }

    double floorY() {
        return ctx.center().getY();
    }

    @Override
    public void onArenaReady() {
        Cuboid b = ctx.arena().bounds();
        World world = ctx.world();
        int y = ctx.center().getBlockY() - 1;
        int step = (long) b.sizeX() * b.sizeZ() > MAX_FLOOR_SAMPLES ? 2 : 1;
        for (int x = b.minX(); x <= b.maxX(); x += step) {
            for (int z = b.minZ(); z <= b.maxZ(); z += step) {
                if (b.horizontalInset(x + 0.5, z + 0.5) < 1.0) {
                    continue;
                }
                if (world.getBlockAt(x, y, z).getType().isSolid() && !world.getBlockAt(x, y + 1, z).getType().isSolid()) {
                    floor.add(new Vec3(x + 0.5, y + 1, z + 0.5));
                }
            }
        }
    }

    /** The meteor appears two ticks before its fall starts (the client needs it before it can glide). */
    public static boolean startsFalling(long ticksLeft, int fallTicks) {
        return ticksLeft <= fallTicks + 2;
    }

    /**
     * Glide time for a meteor spawned {@code ticksLeft} before impact: the glide starts one tick later
     * and ends one tick before impact, which the client draws one tick later - exactly at the impact.
     */
    public static int fallDuration(long ticksLeft) {
        return (int) Math.max(1, Math.min(59, ticksLeft - 2));
    }

    @Override
    public CinematicScript introCinematic() {
        return MeteorPanicIntro.script(ctx, this);
    }

    @Override
    public void start() {
        nextWaveAt = 20;
    }

    @Override
    public void tick() {
        long now = ctx.gameTicks();
        long seconds = now / Ticks.PER_SECOND;
        if (ctx.isOvertime()) {
            tickExtinction(now);
        } else if (now >= nextWaveAt) {
            planWave(now, seconds);
            nextWaveAt = now + MeteorPlanner.intervalTicks(seconds, tuning);
        }
        tickStrikes(now);
    }

    private List<Vec3> alivePositions() {
        List<Vec3> out = new ArrayList<>();
        for (Player p : ctx.alive()) {
            Location l = p.getLocation();
            out.add(new Vec3(l.getX(), l.getY(), l.getZ()));
        }
        return out;
    }

    private void planWave(long now, long seconds) {
        int warning = MeteorPlanner.warningTicks(seconds, tuning);
        double radius = MeteorPlanner.radius(seconds, tuning);
        int count = MeteorPlanner.scaledToFloor(MeteorPlanner.meteorsPerWave(seconds, ctx.aliveCount(), tuning, ctx.random()),
                floor.size());
        List<MeteorPlanner.Strike> planned = MeteorPlanner.planWave(now + warning, floor, alivePositions(), count, radius,
                tuning, ctx.random());
        for (MeteorPlanner.Strike strike : planned) {
            Location ground = new Location(ctx.world(), strike.x(), floorY(), strike.z());
            BlockDisplay marker = ctx.entities().block(ground, Material.RED_STAINED_GLASS.createBlockData(),
                    Transforms.flat(0.2f, 0.06f), d -> {
                        d.setBrightness(new Display.Brightness(15, 15));
                        d.setGlowing(true);
                        d.setGlowColorOverride(Color.RED);
                    });
            if (marker != null) {
                ctx.tasks().later(2, () -> Transforms.animate(marker, Transforms.flat((float) strike.radius(), 0.06f),
                        Math.max(1, warning - 4)));
            }
            TextDisplay label = ctx.entities().text(ground.clone().add(0, 2.2, 0),
                    ctx.message("marker", Messages.ph("n", (warning + 19) / 20)), d -> d.setTransformation(Transforms.item(1.8f)));
            LiveStrike live = new LiveStrike(strike, marker, label);
            Vec3 impact = new Vec3(strike.x(), floorY() + 0.8, strike.z());
            live.from = MeteorFall.start(impact, SKY_HEIGHT, 7, ctx.random().nextDouble() * Math.PI * 2);
            // the meteor is visible high above from the moment the zone is marked: a small glowing rock
            live.last = live.from;
            strikes.add(live);
            // in big waves the rocks appear one after another (visual only: impacts keep their ticks)
            int appearIn = Math.min(warning / 3, (strikes.size() % 5) * 3);
            Runnable showRock = () -> {
                if (!live.falling && strikes.contains(live)) {
                    live.meteor = ctx.entities().block(loc(live.from), Material.MAGMA_BLOCK.createBlockData(),
                            Transforms.centered(0.7f), d -> {
                                d.setTeleportDuration(1);
                                d.setBrightness(new Display.Brightness(15, 15));
                                d.setGlowing(true);
                                d.setGlowColorOverride(Color.fromRGB(255, 120, 30));
                            });
                }
            };
            if (appearIn <= 0) {
                showRock.run();
            } else {
                ctx.tasks().later(appearIn, showRock);
            }
        }
        ctx.sounds().play(ctx.viewers(), "meteor.warning");
        for (Player p : ctx.alive()) {
            p.sendActionBar(ctx.message("incoming", Messages.ph("count", planned.size())));
        }
    }

    private void tickStrikes(long now) {
        Iterator<LiveStrike> it = strikes.iterator();
        while (it.hasNext()) {
            LiveStrike live = it.next();
            MeteorPlanner.Strike s = live.strike;
            Location ground = new Location(ctx.world(), s.x(), floorY(), s.z());
            long left = s.impactTick() - now;
            if (left > 0) {
                if (left % 20 == 0 && live.label != null && live.label.isValid()) {
                    live.label.text(ctx.message("marker", Messages.ph("n", left / 20)));
                }
                // the marker intensifies: slow pulse, then a fast red pulse in the last second
                boolean last = left <= 20;
                if (now % (last ? 3 : 8) == 0) {
                    ctx.fx().ring(ground.clone().add(0, 0.15, 0), s.radius(), last ? 28 : 20, Particle.DUST,
                            SessionFx.dust(last ? Color.fromRGB(255, 20, 10) : Color.fromRGB(255, 90, 30), last ? 1.6f : 1.2f),
                            true);
                }
                if (last && live.marker != null && live.marker.isValid() && now % 4 == 0) {
                    live.marker.setGlowColorOverride((now / 4) % 2 == 0 ? Color.fromRGB(255, 230, 80) : Color.RED);
                }
                if (!live.falling && startsFalling(left, tuning.fallTicks())) {
                    live.falling = true;
                    if (live.meteor != null && live.meteor.isValid()) {
                        Transforms.animate(live.meteor, Transforms.centered(1.7f), Math.max(1, (int) left - 2));
                    }
                    ctx.sounds().playAt(listeners(ground), "meteor.fall", ground);
                }
                if (live.falling) {
                    // accelerate along the slanted path, sent one tick ahead: lands on screen at impact
                    Vec3 impact = new Vec3(s.x(), floorY() + 0.8, s.z());
                    double progress = MeteorFall.progressSentAt(now, s.impactTick(), tuning.fallTicks());
                    Vec3 next = MeteorFall.position(live.from, impact, progress);
                    if (live.meteor != null && live.meteor.isValid()) {
                        live.meteor.teleport(loc(next));
                    }
                    // the client draws the rock at "last" this tick (it reaches "next" one tick later):
                    // the trail ends exactly at the rock, never ahead of it
                    if (live.drawn != null) {
                        trail(live.drawn, live.last);
                    }
                    live.drawn = live.last;
                    live.last = next;
                } else if (live.meteor != null && now % 6 == 0) {
                    ctx.fx().cosmetic(Particle.SMALL_FLAME, loc(live.from), 1, 0.15, 0.01, null);
                }
                continue;
            }
            if (left == 0) {
                impact(live, ground);
            }
            if (live.lingerUntil >= 0 && now <= live.lingerUntil) {
                if (now % 4 == 0) {
                    ctx.fx().cosmetic(Particle.FLAME, ground.clone().add(0, 0.3, 0), 6, s.radius() / 2.5, 0.05,
                            s.radius() / 2.5, 0.01, null);
                }
                if (now % 2 == 0) {
                    for (Player p : ctx.alive()) {
                        Location l = p.getLocation();
                        if (Math.abs(l.getY() - floorY()) < 3 && s.covers(l.getX(), l.getZ(), s.radius() * 0.25)) {
                            ctx.eliminate(p, "burned");
                        }
                    }
                }
                continue;
            }
            ctx.entities().remove(live.marker);
            ctx.entities().remove(live.label);
            ctx.entities().remove(live.meteor);
            it.remove();
        }
    }

    private Location loc(Vec3 v) {
        return new Location(ctx.world(), v.x(), v.y(), v.z());
    }

    /** Players close enough to hear a meteor: sounds stay local instead of reaching the whole lobby. */
    private List<Player> listeners(Location at) {
        List<Player> out = new ArrayList<>();
        for (Player p : ctx.viewers()) {
            if (p.getWorld().equals(at.getWorld()) && p.getLocation().distanceSquared(at) <= 48 * 48) {
                out.add(p);
            }
        }
        return out;
    }

    /** Fire trail between two points of the fall: a streak, flames and (cosmetic) smoke. */
    private void trail(Vec3 from, Vec3 to) {
        Location a = loc(from);
        Location b = loc(to);
        ctx.fx().important(Particle.SMOKE, b, 1, 0.1, 0.0, null);
        ctx.fx().cosmetic(Particle.TRAIL, a, 2, 0.15, 0.0, new Particle.Trail(b, Color.fromRGB(255, 140, 40), 6));
        ctx.fx().cosmetic(Particle.FLAME, b, 2, 0.25, 0.02, null);
        ctx.fx().cosmetic(Particle.LARGE_SMOKE, a, 1, 0.2, 0.01, null);
    }

    private void impact(LiveStrike live, Location ground) {
        MeteorPlanner.Strike s = live.strike;
        Location at = ground.clone().add(0, 0.5, 0);
        // impact: flash, explosion, an expanding shockwave ring, flying debris and smoke that fades
        ctx.fx().important(Particle.FLASH, at, 1, 0, 0, Color.fromRGB(255, 200, 120));
        Effects.explosion(ctx, at, "meteor.impact");
        BlockData debris = ctx.world().getBlockAt(ground.getBlockX(), ground.getBlockY() - 1,
                ground.getBlockZ()).getBlockData();
        if (!debris.getMaterial().isAir()) {
            ctx.fx().cosmetic(Particle.BLOCK, at, 16, s.radius() / 3, 0.3, debris);
        }
        for (int i = 0; i < 3; i++) {
            int step = i;
            ctx.tasks().later(i * 2L, () -> Effects.ring(ctx, ground.clone().add(0, 0.2, 0), s.radius() + 0.6 + step * 1.1,
                    Color.fromRGB(255, 120 + step * 40, 30), step == 0));
        }
        ctx.tasks().later(6, () -> ctx.fx().cosmetic(Particle.CAMPFIRE_COSY_SMOKE, ground.clone().add(0, 0.3, 0), 3,
                s.radius() / 3, 0.01, null));
        ctx.entities().remove(live.meteor);
        live.meteor = null;
        ctx.entities().remove(live.label);
        for (Player p : ctx.alive()) {
            Location l = p.getLocation();
            if (Math.abs(l.getY() - floorY()) >= 3) {
                continue;
            }
            if (s.covers(l.getX(), l.getZ(), 0.2)) {
                Effects.knockback(p, ground, 0.6, 0.8);
                ctx.eliminate(p, "crushed");
            } else if (s.covers(l.getX(), l.getZ(), -2.0)) {
                Effects.knockback(p, ground, 0.5, 0.3);
            }
        }
        survivedStrikes++;
        live.lingerUntil = s.impactTick() + tuning.lingerTicks();
    }

    // ------------------------------------------------------------------ extinction (overtime)

    @Override
    public boolean showsOwnOvertimeBanner() {
        return true;
    }

    @Override
    public void onOvertime() {
        SessionHud.title(ctx.viewers(), ctx.message("overtime-title"), ctx.message("overtime-subtitle"), 4, 50, 10);
        ctx.sounds().play(ctx.viewers(), "meteor.extinction");
        ctx.sounds().play(ctx.viewers(), SoundIds.OVERTIME);
        nextExtinctionAt = ctx.gameTicks() + 40;
    }

    private void tickExtinction(long now) {
        if (extinctionAt < 0 && now >= nextExtinctionAt) {
            safeZones = MeteorPlanner.safeZones(floor, alivePositions(), Math.max(1, extinctionZones),
                    tuning.extinctionSafeRadius(), tuning.extinctionWarningTicks(), ctx.random());
            extinctionZones = Math.max(1, extinctionZones - 1);
            extinctionAt = now + tuning.extinctionWarningTicks();
            for (Vec3 zone : safeZones) {
                Location at = new Location(ctx.world(), zone.x(), floorY(), zone.z());
                BlockDisplay marker = ctx.entities().block(at, Material.LIME_STAINED_GLASS.createBlockData(),
                        Transforms.flat((float) tuning.extinctionSafeRadius(), 0.08f), d -> {
                            d.setBrightness(new Display.Brightness(15, 15));
                            d.setGlowing(true);
                            d.setGlowColorOverride(Color.LIME);
                        });
                if (marker != null) {
                    safeMarkers.add(marker);
                }
            }
            SessionHud.title(ctx.viewers(), ctx.message("extinction-title"), ctx.message("extinction-subtitle"), 0,
                    tuning.extinctionWarningTicks(), 6);
            ctx.sounds().play(ctx.viewers(), "meteor.warning");
        }
        if (extinctionAt >= 0) {
            long left = extinctionAt - now;
            if (now % 6 == 0) {
                for (Vec3 zone : safeZones) {
                    Location at = new Location(ctx.world(), zone.x(), floorY() + 0.2, zone.z());
                    ctx.fx().ring(at, tuning.extinctionSafeRadius(), 24, Particle.DUST,
                            SessionFx.dust(Color.LIME, 1.4f), true);
                    Effects.beam(ctx, at, 8, Color.LIME, true);
                }
            }
            if (left > 0 && left % 20 == 0) {
                for (Player p : ctx.alive()) {
                    Location l = p.getLocation();
                    boolean safe = MeteorPlanner.inAnyZone(l.getX(), l.getZ(), safeZones, tuning.extinctionSafeRadius());
                    p.sendActionBar(ctx.message(safe ? "extinction-safe" : "extinction-run", Messages.ph("n", left / 20)));
                }
                ctx.sounds().play(ctx.viewers(), "meteor.warning", 0.8f + 0.1f * (3 - Math.min(3, left / 20)));
            }
            if (left <= 0) {
                extinctionStrike();
                extinctionAt = -1;
                nextExtinctionAt = now + tuning.extinctionIntervalSeconds() * 20L;
            }
        }
    }

    private void extinctionStrike() {
        for (int i = 0; i < 6 && !floor.isEmpty(); i++) {
            Vec3 spot = floor.get(ctx.random().nextInt(floor.size()));
            if (!MeteorPlanner.inAnyZone(spot.x(), spot.z(), safeZones, tuning.extinctionSafeRadius() + 1)) {
                Effects.explosion(ctx, new Location(ctx.world(), spot.x(), floorY() + 0.5, spot.z()), null);
            }
        }
        ctx.sounds().play(ctx.viewers(), "meteor.impact");
        for (Player p : ctx.alive()) {
            Location l = p.getLocation();
            double margin = 0.3 + ctx.compensationTicks(p) * 0.2;
            if (!MeteorPlanner.inAnyZone(l.getX(), l.getZ(), safeZones, tuning.extinctionSafeRadius() + margin)) {
                ctx.eliminate(p, "extinct");
            }
        }
        safeMarkers.forEach(ctx.entities()::remove);
        safeMarkers.clear();
    }

    // ------------------------------------------------------------------ presentation

    @Override
    public void eliminationEffect(Player player, Location at) {
        ctx.fx().cosmetic(Particle.LAVA, at.clone().add(0, 0.5, 0), 10, 0.4, 0.1, null);
        ctx.sounds().playAt(ctx.viewers(), SoundIds.ELIMINATION, at);
    }

    @Override
    public void victoryEffect(Player winner) {
        Location above = winner.getLocation().add(0, 4, 0);
        BlockDisplay meteor = ctx.entities().block(above, Material.MAGMA_BLOCK.createBlockData(), Transforms.centered(1.6f), d -> {
            d.setBrightness(new Display.Brightness(15, 15));
            d.setGlowing(true);
            d.setGlowColorOverride(Color.ORANGE);
        });
        if (meteor != null) {
            ctx.tasks().later(2, () -> Transforms.animate(meteor, new Transformation(
                    new Vector3f(-0.8f, -0.8f, -0.8f), new Quaternionf().rotateY((float) Math.PI),
                    new Vector3f(1.6f, 1.6f, 1.6f), new Quaternionf()), 60));
        }
        ctx.tasks().repeat(0, 10, () -> ctx.fx().cosmetic(Particle.FLAME, above, 4, 0.5, 0.01, null));
        Effects.confetti(ctx, winner.getLocation().add(0, 1.5, 0));
    }

    @Override
    public Component actionBar(Player player) {
        if (ctx.isOvertime()) {
            return null;
        }
        Location l = player.getLocation();
        for (LiveStrike live : strikes) {
            if (live.lingerUntil < 0 && live.strike.covers(l.getX(), l.getZ(), 0)) {
                return ctx.message("actionbar-danger");
            }
        }
        return ctx.message("actionbar", Messages.ph("strikes", survivedStrikes));
    }

    @Override
    public List<Component> sidebar() {
        return List.of(ctx.message("sidebar-strikes", Messages.ph("strikes", survivedStrikes)),
                ctx.message("sidebar-incoming", Messages.ph("count", strikes.size())));
    }
}
