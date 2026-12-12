package com.cuffcl.arcade.game.games.voidgaze;

import com.cuffcl.arcade.animation.Effects;
import com.cuffcl.arcade.animation.Transforms;
import com.cuffcl.arcade.arena.ArenaBlockTracker;
import com.cuffcl.arcade.arena.ArenaFeature;
import com.cuffcl.arcade.arena.ArenaPoint;
import com.cuffcl.arcade.arena.ArenaRequirements;
import com.cuffcl.arcade.cinematic.CinematicScript;
import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.fx.EffectsProfile;
import com.cuffcl.arcade.fx.SessionFx;
import com.cuffcl.arcade.game.ArcadeGame;
import com.cuffcl.arcade.game.GameContext;
import com.cuffcl.arcade.game.GameDefinition;
import com.cuffcl.arcade.session.SessionHud;
import com.cuffcl.arcade.util.Cuboid;
import com.cuffcl.arcade.util.MathUtil;
import com.cuffcl.arcade.util.Ticks;
import com.cuffcl.arcade.util.Vec3;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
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
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** VOID GAZE: hide behind cover whenever the great eye opens. */
public final class VoidGazeGame extends ArcadeGame {

    public static final String ID = "void_gaze";
    private static final String EYE = "eye";
    private static final double GAZE_RANGE = 96;
    static final Color VOID = Color.fromRGB(150, 40, 220);

    private enum State { IDLE, OPENING, OPEN, CLOSING }

    private final GazeTuning tuning;
    /** Where the Eye is now: it glides round the arena between gazes from MID on (GazeProgression). */
    Vec3 eye;
    private final List<Double> directions = new ArrayList<>();
    /** The Eye's path round the arena centre (radius and current angle). */
    private final double ringRadius;
    private double ringAngle;
    private int glideSide = 1;
    /** Sweep of the current gaze, radians per tick (signed); 0 is a fixed stare. */
    private double sweep;
    /** Overtime's second Eye (null until overtime). */
    private Vec3 eye2;
    private double dir2;
    private double cone2;
    private ItemDisplay eye2Display;
    private int permanentlyDestroyed;
    /** Cover shown see-through (client-side only, still solid and still cover) just before it goes. */
    private final Map<UUID, List<int[]>> seeThrough = new HashMap<>();
    private final Set<UUID> exposedHint = new HashSet<>();
    final BlockSight sight;
    private ItemDisplay eyeDisplay;
    private State state = State.IDLE;
    private long stateEnds;
    private long openedAt;
    private boolean finalGaze;
    private int gazesSurvived;
    private final CoverDecay decay;
    /** Cover blocks a camping player is hiding behind, found when their cover starts to warn. */
    private final Map<UUID, List<int[]>> pendingCover = new HashMap<>();
    /** Crack overlays shown on cover that is destabilising, per camping player. */
    private final Map<UUID, List<BlockDisplay>> overlays = new HashMap<>();
    /** Cover that has vanished: packed block position -> tick it comes back. */
    private final Map<Long, Long> vanished = new HashMap<>();
    private final List<BlockDisplay> ghosts = new ArrayList<>();
    /** Whether the cover layer could be protected (journaled) so cover blocks may vanish. */
    private boolean coverCanVanish;
    private static final int MAX_COVER_BLOCKS = 10;
    private static final int MAX_VANISHED = 60;

    public VoidGazeGame(GameContext ctx) {
        super(ctx);
        this.tuning = ctx.tuning(GazeTuning.class);
        ArenaPoint p = ctx.arena().point(EYE);
        this.eye = p != null ? p.vec() : ctx.arena().center().vec().add(0, 6, 0);
        Vec3 c = ctx.arena().center().vec();
        double fromCentre = Math.hypot(eye.x() - c.x(), eye.z() - c.z());
        this.ringRadius = fromCentre >= 2 ? fromCentre
                : Math.max(2, Math.min(10, ctx.arena().innerRadius() * 0.35));
        this.ringAngle = fromCentre >= 2 ? Math.atan2(eye.z() - c.z(), eye.x() - c.x()) : 0;
        this.sight = new BlockSight(ctx.world(), GAZE_RANGE);
        this.decay = new CoverDecay(tuning.cover());
    }

    @Override
    public void prepare() {
        // cover can only vanish where it was journaled: the band of blocks players hide behind
        Cuboid b = ctx.arena().bounds();
        int floor = ctx.center().getBlockY();
        Cuboid band = Cuboid.of(b.minX(), floor, b.minZ(), b.maxX(),
                Math.min(b.maxY(), floor + 5), b.maxZ());
        long volume = (long) band.sizeX() * band.sizeY() * band.sizeZ();
        if (volume > 0 && volume <= 400_000) {
            ctx.blocks().protect(band);
            coverCanVanish = true;
        }
    }

    public static GameDefinition definition() {
        return GameDefinition.builder(ID)
                .name("Void Gaze")
                .color("#9628dc")
                .icon(Material.ENDER_EYE)
                .tagline("Don't let it see you.")
                .howToPlay("When the eye opens, hide behind cover", "Glowing red means you are visible",
                        "Final gaze: the eye never closes")
                .typicalSeconds(180)
                .players(2, 50)
                .overtimeAfter(160)
                .weight(10)
                .arena(ArenaRequirements.builder()
                        .feature(ArenaFeature.point(EYE, "Eye position",
                                "Stand where the eye should float (high above the arena works best)."))
                        .build())
                .tuning(GazeTuning::load)
                .factory(VoidGazeGame::new)
                .build();
    }

    private Location eyeLocation() {
        return new Location(ctx.world(), eye.x(), eye.y(), eye.z());
    }

    private Transformation eyeTransform(double direction, float openness) {
        float s = (float) tuning.eyeScale();
        Quaternionf rotation = new Quaternionf(new AxisAngle4f((float) (-direction + Math.PI / 2), 0, 1, 0));
        return new Transformation(new Vector3f(), rotation, new Vector3f(s, s * Math.max(0.12f, openness), s),
                new Quaternionf());
    }

    @Override
    public void onArenaReady() {
        eyeDisplay = ctx.entities().item(eyeLocation(), new ItemStack(Material.ENDER_EYE), eyeTransform(0, 0.12f), d -> {
            d.setBrightness(new Display.Brightness(15, 15));
            d.setGlowing(true);
            d.setGlowColorOverride(VOID);
        });
    }

    @Override
    public CinematicScript introCinematic() {
        return VoidGazeIntro.script(ctx, this);
    }

    void animateEye(double direction, float openness, int ticks) {
        Transforms.animate(eyeDisplay, eyeTransform(direction, openness), ticks);
    }

    @Override
    public void start() {
        enter(State.IDLE, ctx.gameTicks());
    }

    private void enter(State next, long now) {
        state = next;
        long elapsed = now;
        switch (next) {
            case IDLE -> {
                int idle = GazeMath.ramp(elapsed, tuning.rampSeconds() * 20, tuning.idleStartTicks(), tuning.idleEndTicks());
                stateEnds = now + idle;
                glide(idle);
            }
            case OPENING -> {
                chooseDirections();
                GazeProgression.Phase phase = GazeProgression.phase(gazesSurvived, finalGaze);
                double speed = GazeProgression.sweep(phase, ctx.arena().innerRadius(), tuning.sweepEdgeSpeedMid(),
                        tuning.sweepEdgeSpeedLate(), ctx.aliveCount());
                int side = phase == GazeProgression.Phase.LATE ? (gazesSurvived % 2 == 0 ? 1 : -1)
                        : ctx.random().nextBoolean() ? 1 : -1;
                sweep = speed * side;
                ctx.debugLog(String.format(Locale.ROOT,
                        "VOID GAZE GAZE %d phase=%s sweep=%.2fdeg/t eye=%.1f,%.1f,%.1f cone=%.0f", gazesSurvived + 1, phase,
                        Math.toDegrees(sweep), eye.x(), eye.y(), eye.z(), tuning.coneDegrees()));
                int warning = GazeMath.ramp(elapsed, tuning.rampSeconds() * 20, tuning.warningStartTicks(),
                        tuning.warningEndTicks());
                stateEnds = now + warning;
                SessionHud.title(ctx.viewers(), Component.empty(), ctx.message("opening"), 0, warning, 4);
                animateEye(directions.get(0), 0.5f, warning);
            }
            case OPEN -> {
                openedAt = now;
                stateEnds = finalGaze ? Long.MAX_VALUE : now + tuning.openTicks();
                animateEye(directions.get(0), 1f, 3);
                ctx.sounds().playAt(ctx.viewers(), "gaze.open", eyeLocation());
                ctx.fx().important(Particle.FLASH, eyeLocation(), 1, 0, 0, VOID);
                for (Player p : ctx.viewers()) {
                    if (ctx.profile(p) != EffectsProfile.LOW) {
                        p.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS,
                                24, 0, false, false, false));
                    }
                }
                for (double direction : directions) {
                    double length = Math.min(GAZE_RANGE, ctx.arena().innerRadius() * 2.0);
                    Location to = new Location(ctx.world(), eye.x() + Math.cos(direction) * length,
                            ctx.center().getY() + 1, eye.z() + Math.sin(direction) * length);
                    ctx.fx().line(eyeLocation(), to, 0.8, Particle.DUST, SessionFx.dust(Color.fromRGB(255, 40, 60), 1.8f),
                            true);
                }
            }
            case CLOSING -> {
                stateEnds = now + tuning.closeTicks();
                animateEye(directions.isEmpty() ? 0 : directions.get(0), 0.12f, tuning.closeTicks());
                ctx.sounds().playAt(ctx.viewers(), "gaze.close", eyeLocation());
                gazesSurvived++;
                clearHints();
            }
            default -> throw new IllegalStateException();
        }
    }

    private void chooseDirections() {
        directions.clear();
        List<Player> alive = ctx.alive();
        double base = alive.isEmpty() ? ctx.random().nextDouble() * MathUtil.TAU
                : GazeMath.angleTo(eye, vec(alive.get(ctx.random().nextInt(alive.size())).getLocation()))
                + (ctx.random().nextDouble() - 0.5) * Math.toRadians(30);
        directions.add(base);
    }

    /**
     * Between gazes (from MID on) the Eye glides to a new place on its ring round the arena: a new
     * viewing angle, so the cover that worked last time may not work now. A slow, visible glide over
     * most of the pause, never a jump; nobody is judged while it moves.
     */
    private void glide(int idleTicks) {
        double degrees = GazeProgression.glideDegrees(GazeProgression.phase(gazesSurvived, finalGaze));
        if (degrees <= 0 || eyeDisplay == null || !eyeDisplay.isValid()) {
            return;
        }
        glideSide = ctx.random().nextInt(3) == 0 ? -glideSide : glideSide;
        ringAngle += Math.toRadians(degrees) * glideSide;
        Vec3 c = ctx.arena().center().vec();
        eye = new Vec3(c.x() + Math.cos(ringAngle) * ringRadius, eye.y(), c.z() + Math.sin(ringAngle) * ringRadius);
        eyeDisplay.setTeleportDuration(Math.max(8, Math.min(40, idleTicks - 6)));
        eyeDisplay.teleport(eyeLocation());
        ctx.sounds().playAt(ctx.viewers(), "gaze.close", eyeLocation(), 0.6f);
        ctx.debugLog(String.format(Locale.ROOT, "VOID GAZE GLIDE %.0f degrees to %.1f,%.1f over %d ticks",
                degrees * glideSide, eye.x(), eye.z(), Math.max(8, Math.min(40, idleTicks - 6))));
    }

    private static Vec3 vec(Location l) {
        return new Vec3(l.getX(), l.getY(), l.getZ());
    }

    private boolean exposed(Player p) {
        Vec3 feet = vec(p.getLocation());
        double half = Math.toRadians(tuning.coneDegrees() / 2);
        for (double direction : directions) {
            if (GazeMath.exposed(eye, direction, half, feet, p.getEyeHeight(), p.getHeight(), sight)) {
                return true;
            }
        }
        return eye2 != null && GazeMath.exposed(eye2, dir2, Math.toRadians(cone2 / 2), feet, p.getEyeHeight(),
                p.getHeight(), sight);
    }

    @Override
    public void tick() {
        long now = ctx.gameTicks();
        if (now % 5 == 0) {
            tickCover(now);
        }
        switch (state) {
            case IDLE -> {
                if (now >= stateEnds) {
                    enter(State.OPENING, now);
                }
            }
            case OPENING -> {
                long left = stateEnds - now;
                int interval = left > 30 ? 20 : left > 12 ? 10 : 5;
                if (left % interval == 0) {
                    ctx.sounds().play(ctx.viewers(), "gaze.heartbeat", 1.0f + (left < 20 ? 0.2f : 0f));
                }
                if (now % 6 == 0) {
                    drawCone(false);
                }
                if (now % 10 == 0) {
                    hint();
                }
                if (now >= stateEnds) {
                    enter(State.OPEN, now);
                }
            }
            case OPEN -> {
                if (finalGaze) {
                    double turn = Math.toRadians(tuning.finalSweepDegreesPerTick());
                    if (eye2 != null) {
                        // two Eyes: each sweeps at the overtime speed, in opposite directions
                        turn = Math.max(Math.toRadians(0.3), GazeProgression.sweep(GazeProgression.Phase.OVERTIME,
                                ctx.arena().innerRadius(), tuning.sweepEdgeSpeedMid(), tuning.sweepEdgeSpeedLate(),
                                ctx.aliveCount()));
                        dir2 -= turn;
                        if (now % 4 == 0 && eye2Display != null) {
                            Transforms.animate(eye2Display, eyeTransform(dir2, 1f), 4);
                        }
                    }
                    for (int i = 0; i < directions.size(); i++) {
                        directions.set(i, directions.get(i) + turn);
                    }
                    if (now % 4 == 0) {
                        Transforms.animate(eyeDisplay, eyeTransform(directions.get(0), 1f), 4);
                    }
                    if (now % 10 == 0) {
                        hint();
                    }
                } else if (sweep != 0 && now - openedAt >= tuning.checkGraceTicks()) {
                    // MID and LATE: the stare moves to one side while open (announced during the warning)
                    for (int i = 0; i < directions.size(); i++) {
                        directions.set(i, directions.get(i) + sweep);
                    }
                    if (now % 4 == 0) {
                        Transforms.animate(eyeDisplay, eyeTransform(directions.get(0), 1f), 4);
                    }
                    if (now % 10 == 0) {
                        hint();
                    }
                }
                if (now % 4 == 0) {
                    drawCone(true);
                }
                if (now - openedAt >= tuning.checkGraceTicks() && (now - openedAt) % tuning.checkInterval() == 0) {
                    for (Player p : ctx.alive()) {
                        if (exposed(p)) {
                            ctx.fx().line(eyeLocation(), p.getLocation().add(0, 1, 0), 0.6, Particle.DUST,
                                    SessionFx.dust(VOID, 1.6f), true);
                            ctx.sounds().playAt(ctx.viewers(), "gaze.caught", p.getLocation());
                            ctx.eliminate(p, "gazed");
                        }
                    }
                }
                if (now >= stateEnds) {
                    enter(State.CLOSING, now);
                }
            }
            case CLOSING -> {
                if (now >= stateEnds) {
                    enter(State.IDLE, now);
                }
            }
            default -> throw new IllegalStateException();
        }
    }

    // ------------------------------------------------------------------ decaying cover

    private void tickCover(long now) {
        for (Player p : ctx.alive()) {
            CoverDecay.Stage change = decay.update(p.getUniqueId(), vec(p.getLocation()), now);
            if (change != null) {
                coverStage(p, change, now);
            }
            CoverDecay.Stage stage = decay.stage(p.getUniqueId());
            if (stage == CoverDecay.Stage.WARNING || stage == CoverDecay.Stage.DESTABILIZING) {
                shake(p, stage, now);
            }
        }
        if (!vanished.isEmpty()) {
            restoreDue(now);
        }
    }

    private void coverStage(Player p, CoverDecay.Stage stage, long now) {
        UUID id = p.getUniqueId();
        switch (stage) {
            case WARNING -> {
                pendingCover.put(id, findCover(p));
                p.sendActionBar(ctx.message("cover-warning"));
                ctx.sounds().play(p, "gaze.cover-warn");
            }
            case DESTABILIZING -> {
                // the cover found at the warning may have been empty: the last cover the player camped
                // behind was still gone then (it is back after cover-gone ticks), so look again
                List<int[]> cover = pendingCover.get(id);
                if (cover == null || cover.isEmpty()) {
                    cover = findCover(p);
                    pendingCover.put(id, cover);
                }
                List<BlockDisplay> list = new ArrayList<>();
                for (int[] b : cover) {
                    BlockDisplay d = ctx.entities().block(
                            new Location(ctx.world(), b[0] + 0.5, b[1], b[2] + 0.5),
                            Material.PURPLE_STAINED_GLASS.createBlockData(), crackOverlay(1.02f), e -> {
                                e.setBrightness(new Display.Brightness(12, 12));
                                e.setGlowColorOverride(VOID);
                            });
                    if (d != null) {
                        list.add(d);
                    }
                }
                overlays.put(id, list);
                p.sendActionBar(ctx.message("cover-destabilizing"));
                ctx.sounds().playAt(ctx.viewers(), "gaze.cover-crack", p.getLocation());
            }
            case GONE -> {
                seeThrough.remove(id);
                List<int[]> cover = pendingCover.remove(id);
                if (cover == null || cover.isEmpty()) {
                    cover = findCover(p);
                }
                if (ctx.debugLogging()) {
                    ctx.debugLog("VOID GAZE COVER GONE " + p.getName() + ": camped " + tuning.cover().goneAfter()
                            + " ticks, " + (cover == null ? 0 : cover.size()) + " cover blocks"
                            + (coverCanVanish ? " vanish" : " CANNOT vanish (cover band too large to journal)"));
                }
                vanish(cover, now);
                clearOverlays(id);
                p.sendActionBar(ctx.message("cover-gone"));
            }
            case SAFE -> {
                pendingCover.remove(id);
                clearOverlays(id);
                showReal(seeThrough.remove(id));
                p.sendActionBar(ctx.message("cover-stable"));
            }
            default -> throw new IllegalStateException();
        }
    }

    /** Warning and destabilising cover trembles and flickers; only what the camper hides behind. */
    private void shake(Player p, CoverDecay.Stage stage, long now) {
        List<int[]> cover = pendingCover.get(p.getUniqueId());
        if (cover == null || cover.isEmpty()) {
            return;
        }
        boolean hard = stage == CoverDecay.Stage.DESTABILIZING;
        if (hard) {
            long left = tuning.cover().goneAfter() - decay.campedTicks(p.getUniqueId(), now);
            p.sendActionBar(ctx.message("cover-countdown", Messages.ph("time", Ticks.formatTenths(Math.max(0, left)))));
            if (left <= 20 && left > 15) {
                // the last second: impossible to miss
                SessionHud.title(p, ctx.message("cover-move-title"), ctx.message("cover-move-subtitle"), 0, 18, 4);
                ctx.sounds().play(p, "gaze.cover-warn", 1.4f);
            }
            if (left <= 15 && !seeThrough.containsKey(p.getUniqueId())) {
                // stable, warning, crack, then see-through (only on screen: the blocks are still real,
                // solid cover until the moment they go), then gone
                seeThrough.put(p.getUniqueId(), cover);
                showAs(cover, Material.PURPLE_STAINED_GLASS);
            }
        }
        int[] b = cover.get((int) ((now / 5) % cover.size()));
        Location at = new Location(ctx.world(), b[0] + 0.5, b[1] + 0.5, b[2] + 0.5);
        BlockData data = ctx.world().getBlockAt(b[0], b[1], b[2]).getBlockData();
        if (data.getMaterial().isAir()) {
            return;
        }
        ctx.fx().personal(p, Particle.BLOCK_CRUMBLE, at, hard ? 6 : 3, 0.35, 0.0, data);
        if (hard) {
            List<BlockDisplay> list = overlays.get(p.getUniqueId());
            if (list != null) {
                boolean lit = (now / 5) % 2 == 0;
                for (BlockDisplay d : list) {
                    if (d.isValid()) {
                        d.setGlowing(lit);
                        Transforms.animate(d, crackOverlay(lit ? 1.06f : 1.0f), 4);
                    }
                }
            }
            if ((now / 5) % 4 == 0) {
                ctx.sounds().playAt(List.of(p), "gaze.cover-tremble", at);
            }
        }
    }

    /** Shows these blocks as {@code material} to everyone in the match (the server blocks are unchanged). */
    private void showAs(List<int[]> blocks, Material material) {
        if (blocks == null || blocks.isEmpty()) {
            return;
        }
        List<BlockState> states = new ArrayList<>();
        for (int[] b : blocks) {
            BlockState st = ctx.world().getBlockAt(b[0], b[1], b[2]).getState();
            if (st.getType().isAir()) {
                continue;
            }
            st.setType(material);
            states.add(st);
        }
        send(states);
    }

    /** Shows these blocks as they really are again. */
    private void showReal(List<int[]> blocks) {
        if (blocks == null || blocks.isEmpty()) {
            return;
        }
        List<BlockState> states = new ArrayList<>();
        for (int[] b : blocks) {
            states.add(ctx.world().getBlockAt(b[0], b[1], b[2]).getState());
        }
        send(states);
    }

    private void send(List<BlockState> states) {
        if (states.isEmpty()) {
            return;
        }
        for (Player p : ctx.viewers()) {
            try {
                p.sendBlockChanges(states);
            } catch (RuntimeException unsupported) {
                return;
            }
        }
    }

    static Transformation crackOverlay(float scale) {
        float offset = -(scale - 1f) / 2f;
        return new Transformation(new Vector3f(-0.5f + offset, offset, -0.5f + offset), new Quaternionf(),
                new Vector3f(scale, scale, scale), new Quaternionf());
    }

    /**
     * The blocks hiding a player from the eye: the solid blocks on the line from their chest to the
     * eye within six blocks of them, plus the rest of that pillar up to two blocks above and below.
     */
    List<int[]> findCover(Player p) {
        List<int[]> found = new ArrayList<>();
        Location chest = p.getLocation().add(0, 1.0, 0);
        Vec3 from = vec(chest);
        Vec3 to = eye;
        Vec3 d = to.subtract(from);
        double length = d.length();
        if (length < 1) {
            return found;
        }
        Vec3 step = d.multiply(0.25 / length);
        int floor = ctx.center().getBlockY();
        Set<Long> seen = new HashSet<>();
        Vec3 point = from;
        for (double travelled = 0; travelled < Math.min(6, length) && found.size() < MAX_COVER_BLOCKS; travelled += 0.25) {
            point = point.add(step);
            int x = (int) Math.floor(point.x());
            int y = (int) Math.floor(point.y());
            int z = (int) Math.floor(point.z());
            if (!ctx.world().getBlockAt(x, y, z).getType().isOccluding()) {
                continue;
            }
            for (int dy = -2; dy <= 2 && found.size() < MAX_COVER_BLOCKS; dy++) {
                int yy = y + dy;
                if (yy < floor || !ctx.world().getBlockAt(x, yy, z).getType().isOccluding()) {
                    continue;
                }
                if (seen.add(ArenaBlockTracker.pack(x, yy, z))) {
                    found.add(new int[] {x, yy, z});
                }
            }
        }
        return found;
    }

    private void vanish(List<int[]> cover, long now) {
        if (cover == null || cover.isEmpty()) {
            return;
        }
        long until = now + tuning.coverGoneTicks();
        for (int[] b : cover) {
            long key = ArenaBlockTracker.pack(b[0], b[1], b[2]);
            if (vanished.containsKey(key) || vanished.size() >= MAX_VANISHED) {
                continue;
            }
            Location at = new Location(ctx.world(), b[0] + 0.5, b[1] + 0.5, b[2] + 0.5);
            BlockData data = ctx.world().getBlockAt(b[0], b[1], b[2]).getBlockData();
            ctx.fx().important(Particle.BLOCK_CRUMBLE, at, 10, 0.4, 0.0, data);
            ctx.fx().cosmetic(Particle.REVERSE_PORTAL, at, 6, 0.3, 0.02, null);
            if (coverCanVanish) {
                try {
                    ctx.blocks().setType(b[0], b[1], b[2], Material.AIR);
                } catch (RuntimeException outsideBand) {
                    continue;
                }
                if (finalGaze && permanentlyDestroyed < tuning.overtimePermanentCover()) {
                    // overtime: this cover is gone for the rest of the match (restored with the arena)
                    permanentlyDestroyed++;
                    ctx.fx().important(Particle.LARGE_SMOKE, at, 4, 0.3, 0.02, null);
                    ctx.debugLog("VOID GAZE COVER DESTROYED FOR GOOD " + b[0] + "," + b[1] + "," + b[2]
                            + " (" + permanentlyDestroyed + " of at most " + tuning.overtimePermanentCover() + ")");
                    continue;
                }
                // a faint ghost shows where the cover was; it blocks neither sight nor movement
                BlockDisplay ghost = ctx.entities().block(
                        new Location(ctx.world(), b[0] + 0.5, b[1], b[2] + 0.5),
                        Material.GRAY_STAINED_GLASS.createBlockData(), crackOverlay(0.98f),
                        e -> e.setBrightness(new Display.Brightness(4, 4)));
                if (ghost != null) {
                    ghosts.add(ghost);
                }
                vanished.put(key, until);
            }
        }
        Location first = new Location(ctx.world(), cover.get(0)[0] + 0.5, cover.get(0)[1] + 0.5, cover.get(0)[2] + 0.5);
        ctx.sounds().playAt(ctx.viewers(), "gaze.cover-vanish", first);
    }

    /** Brings vanished cover back once nobody stands inside it. */
    private void restoreDue(long now) {
        boolean any = false;
        var it = vanished.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            if (now < e.getValue()) {
                continue;
            }
            long key = e.getKey();
            int x = ArenaBlockTracker.unpackX(key);
            int y = ArenaBlockTracker.unpackY(key);
            int z = ArenaBlockTracker.unpackZ(key);
            if (occupied(x, y, z)) {
                e.setValue(now + 10);
                continue;
            }
            ctx.blocks().restore(x, y, z);
            ctx.fx().cosmetic(Particle.PORTAL, new Location(ctx.world(), x + 0.5, y + 0.5, z + 0.5), 8, 0.3, 0.1, null);
            it.remove();
            any = true;
        }
        if (any) {
            ghosts.removeIf(g -> {
                Location l = g.getLocation();
                long key = ArenaBlockTracker.pack(l.getBlockX(), l.getBlockY(), l.getBlockZ());
                if (!vanished.containsKey(key)) {
                    ctx.entities().remove(g);
                    return true;
                }
                return false;
            });
            ctx.sounds().play(ctx.viewers(), "gaze.cover-restore");
        }
    }

    private boolean occupied(int x, int y, int z) {
        for (Player p : ctx.viewers()) {
            Location l = p.getLocation();
            if (l.getBlockX() == x && l.getBlockZ() == z && (l.getBlockY() == y || l.getBlockY() + 1 == y)) {
                return true;
            }
        }
        return false;
    }

    private void clearOverlays(UUID id) {
        List<BlockDisplay> list = overlays.remove(id);
        if (list != null) {
            list.forEach(ctx.entities()::remove);
        }
    }

    /** Number of cover blocks currently vanished (QA and tests). */
    int vanishedCover() {
        return vanished.size();
    }

    private void hint() {
        for (Player p : ctx.alive()) {
            boolean visible = exposed(p);
            if (visible) {
                if (exposedHint.add(p.getUniqueId())) {
                    ctx.sounds().play(p, "gaze.exposed");
                }
                ctx.hud().glow(p, SessionHud.Glow.RED);
                p.sendActionBar(ctx.message("visible"));
            } else {
                if (exposedHint.remove(p.getUniqueId())) {
                    ctx.hud().glow(p, SessionHud.Glow.NONE);
                }
                p.sendActionBar(ctx.message("hidden"));
            }
        }
    }

    private void clearHints() {
        for (UUID id : exposedHint) {
            Player p = ctx.participant(id);
            if (p != null && ctx.isAlive(p)) {
                ctx.hud().glow(p, SessionHud.Glow.NONE);
            }
        }
        exposedHint.clear();
    }

    private void drawCone(boolean open) {
        double half = Math.toRadians(tuning.coneDegrees() / 2);
        double y = ctx.center().getY() + 0.3;
        Location from = new Location(ctx.world(), eye.x(), y, eye.z());
        Color color = open ? Color.fromRGB(255, 40, 60) : VOID;
        double length = Math.min(GAZE_RANGE, ctx.arena().innerRadius() * 2.2);
        for (double direction : directions) {
            for (double edge : new double[] {direction - half, direction + half}) {
                Location to = from.clone().add(Math.cos(edge) * length, 0, Math.sin(edge) * length);
                ctx.fx().line(from, to, 1.2, Particle.DUST, SessionFx.dust(color, 1.5f), true);
            }
            if (!open && sweep != 0) {
                // which way the stare will move once it opens: a short dashed line beyond that edge
                double ahead = direction + Math.signum(sweep) * (half + Math.toRadians(12));
                Location to = from.clone().add(Math.cos(ahead) * length * 0.6, 0, Math.sin(ahead) * length * 0.6);
                ctx.fx().line(from, to, 2.0, Particle.DUST, SessionFx.dust(Color.fromRGB(255, 160, 220), 1.1f), true);
            }
        }
        if (eye2 != null) {
            double half2 = Math.toRadians(cone2 / 2);
            Location from2 = new Location(ctx.world(), eye2.x(), y, eye2.z());
            for (double edge : new double[] {dir2 - half2, dir2 + half2}) {
                Location to = from2.clone().add(Math.cos(edge) * length, 0, Math.sin(edge) * length);
                ctx.fx().line(from2, to, 1.2, Particle.DUST, SessionFx.dust(color, 1.5f), true);
            }
        }
    }

    @Override
    public boolean showsOwnOvertimeBanner() {
        return true;
    }

    @Override
    public void onOvertime() {
        finalGaze = true;
        SessionHud.title(ctx.viewers(), ctx.message("overtime-title"), ctx.message("overtime-subtitle"), 4, 45, 10);
        ctx.sounds().play(ctx.viewers(), "overtime");
        if (directions.isEmpty()) {
            chooseDirections();
        }
        enter(State.OPEN, ctx.gameTicks());
        openedAt = ctx.gameTicks() + 30;
        // a QA preview shows it with a single tester too
        if (tuning.overtimeSecondEye() && (ctx.aliveCount() >= 2 || ctx.qa() != null)) {
            openSecondEye();
        }
    }

    /** Overtime: a second Eye on the far side of the arena, fading in, staring the other way round. */
    private void openSecondEye() {
        Vec3 c = ctx.arena().center().vec();
        double angle = ringAngle + Math.PI;
        eye2 = new Vec3(c.x() + Math.cos(angle) * ringRadius, eye.y(), c.z() + Math.sin(angle) * ringRadius);
        List<Player> alive = ctx.alive();
        dir2 = alive.isEmpty() ? angle + Math.PI
                : GazeMath.angleTo(eye2, vec(alive.get(ctx.random().nextInt(alive.size())).getLocation()));
        cone2 = GazeProgression.secondEyeCone(tuning.coneDegrees(), ctx.aliveCount());
        Location at = new Location(ctx.world(), eye2.x(), eye2.y(), eye2.z());
        eye2Display = ctx.entities().item(at, new ItemStack(Material.ENDER_EYE), eyeTransform(dir2, 0.05f), d -> {
            d.setBrightness(new Display.Brightness(15, 15));
            d.setGlowing(true);
            d.setGlowColorOverride(Color.fromRGB(255, 40, 60));
        });
        Transforms.animate(eye2Display, eyeTransform(dir2, 1f), 30);
        ctx.sounds().playAt(ctx.viewers(), "gaze.open", at);
        ctx.fx().important(Particle.FLASH, at, 1, 0, 0, VOID);
        ctx.broadcast(ctx.message("second-eye"));
        ctx.debugLog(String.format(Locale.ROOT, "VOID GAZE SECOND EYE at %.1f,%.1f,%.1f cone=%.0f alive=%d",
                eye2.x(), eye2.y(), eye2.z(), cone2, ctx.aliveCount()));
    }

    @Override
    public void onEliminated(Player player) {
        exposedHint.remove(player.getUniqueId());
        forgetCamper(player.getUniqueId());
    }

    @Override
    public void onLeave(UUID playerId) {
        exposedHint.remove(playerId);
        forgetCamper(playerId);
    }

    private void forgetCamper(UUID id) {
        decay.forget(id);
        pendingCover.remove(id);
        clearOverlays(id);
        showReal(seeThrough.remove(id));
    }

    /** Cover destroyed for good in overtime (QA and tests). */
    int permanentlyDestroyed() {
        return permanentlyDestroyed;
    }

    @Override
    public double tieBreakScore(UUID playerId) {
        Player p = ctx.participant(playerId);
        return p == null ? 0 : p.getLocation().distanceSquared(eyeLocation());
    }

    @Override
    public void eliminationEffect(Player player, Location at) {
        ctx.fx().cosmetic(Particle.REVERSE_PORTAL, at.clone().add(0, 1, 0), 30, 0.4, 0.05, null);
    }

    @Override
    public void victoryEffect(Player winner) {
        double toWinner = GazeMath.angleTo(eye, vec(winner.getLocation()));
        animateEye(toWinner, 1f, 15);
        ctx.tasks().later(30, () -> {
            animateEye(toWinner, 0.12f, 12);
            ctx.sounds().playAt(ctx.viewers(), "gaze.close", eyeLocation());
        });
        ctx.tasks().later(45, () -> Effects.confetti(ctx, winner.getLocation().add(0, 1.5, 0)));
    }

    @Override
    public Component actionBar(Player player) {
        if (state == State.OPENING || state == State.OPEN && finalGaze) {
            return null;
        }
        return state == State.OPEN ? ctx.message("open-actionbar") : ctx.message("closed-actionbar");
    }

    @Override
    public List<Component> sidebar() {
        return List.of(ctx.message("sidebar-gazes", Messages.ph("gazes", gazesSurvived)),
                ctx.message("sidebar-state", Messages.ph("state", state.name())));
    }
}
