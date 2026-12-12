package com.cuffcl.arcade.game.games.hexfall;

import com.cuffcl.arcade.animation.Effects;
import com.cuffcl.arcade.animation.Transforms;
import com.cuffcl.arcade.arena.ArenaBlockTracker;
import com.cuffcl.arcade.arena.ArenaFeature;
import com.cuffcl.arcade.arena.ArenaRequirements;
import com.cuffcl.arcade.cinematic.CinematicScript;
import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.fx.SoundIds;
import com.cuffcl.arcade.game.ArcadeGame;
import com.cuffcl.arcade.game.GameContext;
import com.cuffcl.arcade.game.GameDefinition;
import com.cuffcl.arcade.session.SessionHud;
import com.cuffcl.arcade.ui.menu.ItemBuilder;
import com.cuffcl.arcade.util.Cuboid;
import com.cuffcl.arcade.util.ServerCompat;
import java.util.ArrayDeque;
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
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.BlockState;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** HEXFALL: every tile you touch cracks and falls. Drop through the layers last. */
public final class HexfallGame extends ArcadeGame {

    public static final String ID = "hexfall";
    private static final String LAYERS = "layers";
    private static final double[][] FOOTPRINT = {{-0.3, -0.3}, {0.3, -0.3}, {-0.3, 0.3}, {0.3, 0.3}};
    /**
     * A tile cracks while the feet are at most this far above it, not only on contact: a normal jump
     * peaks at 1.25 blocks, so holding W and hammering SPACE cracks every tile under the path, exactly
     * like walking. Only the double jump (much higher) carries a player over tiles without cracking them.
     */
    static final double CRACK_HEIGHT = 1.3;
    private static final int SLOT_JUMP = 0;
    private static final int SLOT_RESTORE = 1;

    final HexfallTuning tuning;
    final TileGrid grid;
    private final Map<UUID, Integer> jumpsLeft = new HashMap<>();
    private final Map<UUID, Integer> restoresLeft = new HashMap<>();
    private final Map<UUID, Integer> lowestLayer = new HashMap<>();
    private final Map<UUID, HexfallSupport> support = new HashMap<>();
    /** Jump key state per player from the client's input packets (the double jump is a fresh press in the air). */
    private final Map<UUID, Boolean> jumpHeld = new HashMap<>();
    private final Map<UUID, Long> leftGroundAt = new HashMap<>();
    /** Hover corrections applied (QA and tests read this). */
    private int hoverCorrections;
    private boolean meltdown;
    /** Cracked tiles in crack order with the warning stage they are showing. */
    private final LinkedHashMap<Long, Warned> warned = new LinkedHashMap<>();
    /** Reused falling-tile visuals: a fixed pool, never one entity per tile. */
    private final ArrayDeque<BlockDisplay> fallPool = new ArrayDeque<>();
    private int fallDisplays;
    private static final int MAX_FALL_DISPLAYS = 24;
    /** Crack overlays are sent to players this close to the tile; a far tile's cracks are not readable anyway. */
    private static final double OVERLAY_RADIUS = 32;

    private static final class Warned {
        final long crackedAt;
        TileWarning.Stage shown = TileWarning.Stage.CRACK;

        Warned(long crackedAt) {
            this.crackedAt = crackedAt;
        }
    }

    public HexfallGame(GameContext ctx) {
        super(ctx);
        this.tuning = ctx.tuning(HexfallTuning.class);
        this.grid = new TileGrid(ctx.arena().regions(LAYERS));
    }

    public static GameDefinition definition() {
        return GameDefinition.builder(ID)
                .name("Hexfall")
                .color("#f7971e")
                .icon(Material.RED_TERRACOTTA)
                .tagline("Keep moving. The floor won't wait.")
                .howToPlay("Tiles crack and fall after you touch them", "Drop through the layers carefully",
                        "One double jump, one safe platform")
                .typicalSeconds(180)
                .players(2, 60)
                .overtimeAfter(160)
                .weight(5)
                .arena(ArenaRequirements.builder()
                        .feature(ArenaFeature.regions(LAYERS, 1, 8, "Floor layers",
                                "Select each floor layer (top to bottom, any order) and save it."))
                        .check(d -> {
                            List<Cuboid> layers = d.allRegions().getOrDefault(LAYERS, List.of());
                            for (Cuboid c : layers) {
                                if (c.volume() > 40_000) {
                                    return List.of("a floor layer is larger than 40,000 blocks");
                                }
                            }
                            return List.of();
                        })
                        .build())
                .tuning(HexfallTuning::load)
                .factory(HexfallGame::new)
                .build();
    }

    @Override
    public void prepare() {
        grid.layers().forEach(ctx.blocks()::protect);
    }

    @Override
    public Location spawnLocation(Player player, int index, int total) {
        if (!ctx.arena().spawns().isEmpty() || grid.layers().isEmpty()) {
            return super.spawnLocation(player, index, total);
        }
        Cuboid top = grid.layers().get(0);
        int x = top.minX() + ctx.random().nextInt(top.sizeX());
        int z = top.minZ() + ctx.random().nextInt(top.sizeZ());
        Location loc = new Location(ctx.world(), x + 0.5, top.maxY() + 1, z + 0.5);
        loc.setYaw(ctx.random().nextInt(360));
        return loc;
    }

    @Override
    public CinematicScript introCinematic() {
        return HexfallIntro.script(ctx, this);
    }

    @Override
    public void start() {
        for (Player p : ctx.alive()) {
            UUID id = p.getUniqueId();
            if (tuning.doubleJump() && tuning.doubleJumpUses() > 0) {
                jumpsLeft.put(id, tuning.doubleJumpUses());
                p.getInventory().setItem(SLOT_JUMP, ItemBuilder.of(Material.FEATHER, tuning.doubleJumpUses())
                        .name(ctx.message("item-jump")).lore(ctx.messages().lines("games.hexfall.item-jump-lore")).build());
            }
            if (tuning.restorePlatform() && tuning.restoreUses() > 0) {
                restoresLeft.put(id, tuning.restoreUses());
                p.getInventory().setItem(SLOT_RESTORE, ItemBuilder.of(Material.MAGMA_CREAM, tuning.restoreUses())
                        .name(ctx.message("item-restore")).lore(ctx.messages().lines("games.hexfall.item-restore-lore")).build());
            }
        }
    }

    @Override
    public void tick() {
        long now = ctx.gameTicks();
        if (now > tuning.startGraceTicks()) {
            for (Player p : ctx.alive()) {
                crackUnder(p, now);
            }
        }
        int delay = TileGrid.crackDelay(now, meltdown, tuning);
        animateWarnings(now, delay);
        for (TileGrid.Pos pos : grid.advance(now, delay)) {
            warned.remove(ArenaBlockTracker.pack(pos.x(), pos.y(), pos.z()));
            ctx.blocks().setType(pos.x(), pos.y(), pos.z(), Material.AIR);
            // a little wider than where it was sent: someone who walked away still has it removed
            crackOverlay(pos.x(), pos.y(), pos.z(), 0f, OVERLAY_RADIUS + 16);
            drop(pos, now);
        }
        if (meltdown && tuning.meltdownRandomCracksPerSecond() > 0 && now % 20 == 0) {
            for (TileGrid.Pos pos : grid.randomSolid(tuning.meltdownRandomCracksPerSecond(), ctx.random())) {
                if (grid.crack(pos.x(), pos.y(), pos.z(), now)) {
                    cracked(pos.x(), pos.y(), pos.z(), now);
                }
            }
        }
        for (Player p : ctx.alive()) {
            guardSupport(p, now);
        }
        if (now % 2 == 0) {
            double eliminationY = grid.bottomY() - 3;
            for (Player p : ctx.alive()) {
                double y = p.getLocation().getY();
                if (y < eliminationY) {
                    ctx.eliminate(p, "fell");
                } else {
                    trackLayer(p, y);
                }
            }
        }
    }

    private void trackLayer(Player p, double y) {
        int layer = grid.layerOf((int) Math.floor(y) - 1);
        if (layer >= 0) {
            Integer previous = lowestLayer.put(p.getUniqueId(), Math.max(layer, lowestLayer.getOrDefault(p.getUniqueId(), 0)));
            if (previous != null && layer > previous) {
                p.sendActionBar(ctx.message("layer-down", Messages.ph("layer", layer + 1)));
            }
        }
    }

    /**
     * Every movement packet, not only the position each tick ends with: a player spamming jump rests on
     * the floor for one client tick, and when that landing and the next jump reach the server in the
     * same tick, the tick only ever sees them in the air (the tile under them never cracked).
     */
    @Override
    public void onMove(Player player, Location from, Location to) {
        long now = ctx.gameTicks();
        if (now > tuning.startGraceTicks()) {
            crackUnder(player, to, now);
        }
        @SuppressWarnings("deprecation")
        boolean ground = player.isOnGround();
        if (ground) {
            leftGroundAt.remove(player.getUniqueId());
        } else {
            leftGroundAt.putIfAbsent(player.getUniqueId(), now);
        }
        if (supported(to)) {
            support.computeIfAbsent(player.getUniqueId(), id -> new HexfallSupport()).supportedAt(now, to.getY());
        }
        trace(player, from, to, now);
    }

    private void crackUnder(Player p, long now) {
        crackUnder(p, p.getLocation(), now);
    }

    private void crackUnder(Player p, Location loc, long now) {
        // the highest tile under each corner of the hitbox within CRACK_HEIGHT of the feet: the tile a
        // player stands on, and the tile under a normal jump (never one on a layer far below)
        int top = (int) Math.floor(loc.getY() - 0.05);
        int bottom = (int) Math.floor(loc.getY() - CRACK_HEIGHT);
        boolean any = false;
        for (double[] offset : FOOTPRINT) {
            int x = (int) Math.floor(loc.getX() + offset[0]);
            int z = (int) Math.floor(loc.getZ() + offset[1]);
            for (int y = top; y >= bottom; y--) {
                TileGrid.State state = grid.state(x, y, z);
                if (state == null || state == TileGrid.State.GONE) {
                    continue;
                }
                if (grid.crack(x, y, z, now)) {
                    cracked(x, y, z, now);
                    any = true;
                }
                break;
            }
        }
        if (any && now % 3 == 0) {
            ctx.sounds().playAt(List.of(p), "hex.crack", loc, 1.0f);
        }
    }

    // ------------------------------------------------------------------ server-side support

    /**
     * The server decides whether the floor holds a player, whatever the client shows or claims: a
     * player with no block under the full hitbox for longer than a jump, the double jump or their
     * ping explains is corrected. The real blocks are sent again (a client still showing a dropped
     * tile loses it), any flight is switched off and the player is put back where the server has
     * them, which, with nothing under them, means they fall.
     */
    private void guardSupport(Player p, long now) {
        if (p.getGameMode() == GameMode.SPECTATOR || p.getGameMode() == GameMode.CREATIVE) {
            return;
        }
        Location loc = p.getLocation();
        boolean supported = supported(loc);
        int pingTicks = Math.min(20, Math.max(0, p.getPing()) / 50);
        HexfallSupport s = support.computeIfAbsent(p.getUniqueId(), id -> new HexfallSupport());
        @SuppressWarnings("deprecation")
        boolean clientGround = p.isOnGround();
        HexfallSupport.Verdict verdict = s.update(now, loc.getY(), supported, clientGround, pingTicks);
        if (verdict != HexfallSupport.Verdict.HOVER) {
            return;
        }
        hoverCorrections++;
        if (loc.getY() < grid.bottomY() + 0.5) {
            // held up inside or under the last layer with nothing below: they fell through the floor
            ctx.debugLog(String.format(Locale.ROOT, "HEXFALL HOVER %s tick=%d y=%.4f below the last layer: out (%s)",
                    p.getName(), now, loc.getY(), s.reason()));
            ctx.eliminate(p, "fell");
            return;
        }
        ctx.debugLog(String.format(Locale.ROOT,
                "HEXFALL HOVER %s tick=%d x=%.3f y=%.4f z=%.3f ping=%dms clientGround=%s flying=%s allowFlight=%s %s",
                p.getName(), now, loc.getX(), loc.getY(), loc.getZ(), p.getPing(), clientGround, p.isFlying(),
                p.getAllowFlight(), s.reason()));
        resyncBelow(p, loc);
        if (p.isFlying()) {
            p.setFlying(false);
        }
        if (p.getAllowFlight()) {
            p.setAllowFlight(false);
        }
        Location back = loc.clone();
        back.setY(loc.getY() - s.correctionDrop(now));
        p.teleport(back);
        p.setVelocity(new Vector(0, -0.3, 0));
        s.reset(now, back.getY());
    }

    /** Whether any block collides directly under the player's full 0.6 x 0.6 hitbox. */
    static boolean supported(Location loc) {
        World world = loc.getWorld();
        if (world == null) {
            return true;
        }
        double x = loc.getX();
        double y = loc.getY();
        double z = loc.getZ();
        try {
            return world.hasCollisionsIn(new BoundingBox(x - 0.299, y - 0.08, z - 0.299,
                    x + 0.299, y - 1.0E-4, z + 0.299));
        } catch (RuntimeException | AbstractMethodError unsupported) {
            int below = (int) Math.floor(y - 0.05);
            for (double[] offset : FOOTPRINT) {
                if (world.getBlockAt((int) Math.floor(x + offset[0] * 0.997), below,
                        (int) Math.floor(z + offset[1] * 0.997)).getType().isSolid()) {
                    return true;
                }
            }
            return false;
        }
    }

    /** Sends the player the real blocks under and around their feet (a ghost tile on their screen goes). */
    private void resyncBelow(Player p, Location loc) {
        List<BlockState> states = new ArrayList<>();
        int bx = loc.getBlockX();
        int bz = loc.getBlockZ();
        int by = (int) Math.floor(loc.getY() - 0.05);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dy = -1; dy <= 0; dy++) {
                    states.add(ctx.world().getBlockAt(bx + dx, by + dy, bz + dz).getState());
                }
            }
        }
        try {
            p.sendBlockChanges(states);
        } catch (RuntimeException unsupported) {
            // the teleport still puts the player where the server has them
        }
    }

    /**
     * QA trace of one movement packet: what the server has for the player and under the full hitbox.
     * Only in QA sessions or with debug on.
     */
    private void trace(Player p, Location from, Location to, long now) {
        if (!ctx.debugLogging()) {
            return;
        }
        StringBuilder under = new StringBuilder();
        int y = (int) Math.floor(to.getY() - 0.05);
        Set<Long> seen = new HashSet<>();
        for (double[] offset : FOOTPRINT) {
            int x = (int) Math.floor(to.getX() + offset[0] * 0.997);
            int z = (int) Math.floor(to.getZ() + offset[1] * 0.997);
            if (!seen.add(ArenaBlockTracker.pack(x, y, z))) {
                continue;
            }
            TileGrid.State st = grid.state(x, y, z);
            under.append(x).append(',').append(y).append(',').append(z).append('=')
                    .append(ctx.world().getBlockAt(x, y, z).getType().name())
                    .append('/').append(st == null ? "-" : st.name()).append(' ');
        }
        HexfallSupport s = support.get(p.getUniqueId());
        @SuppressWarnings("deprecation")
        boolean clientGround = p.isOnGround();
        ctx.debugLog(String.format(Locale.ROOT,
                "HEXTRACE %s tick=%d y=%.4f dy=%.4f ground=%s supported=%s flying=%s allowFlight=%s jumpsLeft=%d"
                        + " jumpKey=%s ping=%d air=%d under=[%s]",
                p.getName(), now, to.getY(), to.getY() - from.getY(), clientGround, supported(to), p.isFlying(),
                p.getAllowFlight(), jumpsLeft.getOrDefault(p.getUniqueId(), 0),
                jumpHeld.getOrDefault(p.getUniqueId(), false), p.getPing(), s == null ? 0 : s.airTicks(now),
                under.toString().trim()));
    }

    // ------------------------------------------------------------------ tile warning: CRACK, FLASH, FADE, DROP

    private void cracked(int x, int y, int z, long now) {
        ctx.blocks().setType(x, y, z, tuning.crackedMaterial());
        warned.put(ArenaBlockTracker.pack(x, y, z), new Warned(now));
        crackOverlay(x, y, z, 0.3f, OVERLAY_RADIUS);
        Location at = new Location(ctx.world(), x + 0.5, y + 1.02, z + 0.5);
        // the block change is the warning; the crumble is decoration and yields to the budget
        ctx.fx().cosmetic(Particle.BLOCK_CRUMBLE, at, 3, 0.3, 0.0, tuning.crackedMaterial().createBlockData());
    }

    /** Moves every cracked tile to the warning stage its age calls for (each stage is applied once). */
    private void animateWarnings(long now, int delay) {
        for (Map.Entry<Long, Warned> e : warned.entrySet()) {
            Warned w = e.getValue();
            TileWarning.Stage stage = TileWarning.stage(now - w.crackedAt, delay);
            if (stage == w.shown || stage == TileWarning.Stage.DROP) {
                continue;
            }
            long key = e.getKey();
            int x = ArenaBlockTracker.unpackX(key);
            int y = ArenaBlockTracker.unpackY(key);
            int z = ArenaBlockTracker.unpackZ(key);
            if (grid.state(x, y, z) != TileGrid.State.CRACKED) {
                continue;
            }
            Location at = new Location(ctx.world(), x + 0.5, y + 1.02, z + 0.5);
            if (stage == TileWarning.Stage.FLASH && w.shown == TileWarning.Stage.CRACK) {
                // a one-tick white flicker, then back to cracked: "it is going"
                ctx.blocks().setType(x, y, z, Material.WHITE_CONCRETE);
                crackOverlay(x, y, z, 0.6f, OVERLAY_RADIUS);
                ctx.tasks().later(2, () -> {
                    if (grid.state(x, y, z) == TileGrid.State.CRACKED
                            && warned.get(key) != null && warned.get(key).shown == TileWarning.Stage.FLASH) {
                        ctx.blocks().setType(x, y, z, tuning.crackedMaterial());
                    }
                });
                ctx.fx().cosmetic(Particle.BLOCK_CRUMBLE, at, 4, 0.3, 0.0, tuning.crackedMaterial().createBlockData());
            } else if (stage == TileWarning.Stage.FADE) {
                // see-through but still solid: the last moment to step off
                ctx.blocks().setType(x, y, z, Material.RED_STAINED_GLASS);
                crackOverlay(x, y, z, 0.9f, OVERLAY_RADIUS);
                ctx.fx().cosmetic(Particle.SMALL_FLAME, at, 1, 0.25, 0.0, null);
                if ((x + z) % 2 == 0) {
                    ctx.sounds().playAt(nearby(at), "hex.fade", at);
                }
            }
            w.shown = stage;
        }
    }

    /**
     * The vanilla block-breaking overlay on a tile, heavier at every warning stage: a packet to the
     * players near it, no entity. Each tile has its own (negative) source id so many tiles can show
     * cracks at once; 0 removes the overlay.
     */
    private void crackOverlay(int x, int y, int z, float progress, double radius) {
        Location at = new Location(ctx.world(), x, y, z);
        int source = -1 - (int) (ArenaBlockTracker.pack(x, y, z) & 0x3fffffffL);
        double r2 = radius * radius;
        for (Player p : ctx.viewers()) {
            if (p.getWorld().equals(at.getWorld()) && p.getLocation().distanceSquared(at) <= r2) {
                ServerCompat.blockDamage(p, at, progress, source);
            }
        }
    }

    /** Players within 12 blocks: tile sounds are local, never sent to the whole lobby. */
    private List<Player> nearby(Location at) {
        List<Player> out = new ArrayList<>();
        for (Player p : ctx.viewers()) {
            if (p.getWorld().equals(at.getWorld()) && p.getLocation().distanceSquared(at) <= 144) {
                out.add(p);
            }
        }
        return out;
    }

    /** The tile falls away: a pooled display drops and shrinks where the block was. */
    private void drop(TileGrid.Pos pos, long now) {
        Location at = new Location(ctx.world(), pos.x() + 0.5, pos.y(), pos.z() + 0.5);
        if ((pos.x() + pos.z()) % 3 == 0) {
            ctx.fx().cosmetic(Particle.BLOCK, at.clone().add(0, 0.5, 0), 4, 0.25, 0.02,
                    tuning.crackedMaterial().createBlockData());
        }
        BlockDisplay d = fallPool.poll();
        if (d == null && fallDisplays < MAX_FALL_DISPLAYS) {
            d = ctx.entities().block(at, Material.RED_STAINED_GLASS.createBlockData(), Transforms.box(1f, 1f, 1f),
                    e -> e.setTeleportDuration(0));
            if (d != null) {
                fallDisplays++;
            }
        }
        if (d == null || !d.isValid()) {
            return;
        }
        BlockDisplay shown = d;
        shown.teleport(at);
        shown.setInterpolationDuration(0);
        shown.setTransformation(Transforms.box(1f, 1f, 1f));
        ctx.tasks().later(1, () -> {
            Transformation fall = new Transformation(new Vector3f(-0.15f, -3.0f, -0.15f),
                    new Quaternionf(), new Vector3f(0.3f, 0.3f, 0.3f), new Quaternionf());
            Transforms.animate(shown, fall, 10);
        });
        ctx.tasks().later(12, () -> {
            if (shown.isValid()) {
                shown.setInterpolationDuration(0);
                shown.setTransformation(new Transformation(new Vector3f(),
                        new Quaternionf(), new Vector3f(0, 0, 0), new Quaternionf()));
                fallPool.add(shown);
            }
        });
    }

    /**
     * The double jump: a fresh press of the jump key while in the air (read from the client's input
     * packets). Flight is never involved, so no client can hover by toggling it, and holding SPACE
     * does nothing extra: only a new press in the air after leaving the ground uses the one charge.
     */
    @Override
    public void onInput(Player player, boolean jump, boolean sneak) {
        UUID id = player.getUniqueId();
        boolean wasHeld = jumpHeld.getOrDefault(id, false);
        jumpHeld.put(id, jump);
        if (!jump || wasHeld) {
            return;
        }
        @SuppressWarnings("deprecation")
        boolean ground = player.isOnGround();
        long now = ctx.gameTicks();
        Long left = leftGroundAt.get(id);
        // a press on the ground is a normal jump; in the air it needs at least two ticks of air (not the
        // take-off packet of a normal jump)
        if (ground || left == null || now - left < 2) {
            return;
        }
        doubleJump(player);
    }

    private boolean doubleJump(Player player) {
        int left = jumpsLeft.getOrDefault(player.getUniqueId(), 0);
        if (left <= 0) {
            return false;
        }
        jumpsLeft.put(player.getUniqueId(), left - 1);
        Vector look = player.getLocation().getDirection().setY(0);
        if (look.lengthSquared() > 1.0E-4) {
            look.normalize().multiply(0.45);
        }
        player.setVelocity(look.setY(0.85));
        support.computeIfAbsent(player.getUniqueId(), k -> new HexfallSupport()).doubleJumped(ctx.gameTicks());
        consume(player, SLOT_JUMP);
        ctx.sounds().playAt(ctx.viewers(), "hex.double_jump", player.getLocation());
        ctx.fx().cosmetic(Particle.CLOUD, player.getLocation(), 10, 0.3, 0.02, null);
        ctx.debugLog("HEXFALL DOUBLE-JUMP " + player.getName() + " tick=" + ctx.gameTicks() + " left=" + (left - 1));
        return true;
    }

    /** Flight is never granted in Hexfall; a toggle (another plugin, a stale ability) is refused. */
    @Override
    public boolean onToggleFlight(Player player) {
        player.setFlying(false);
        player.setAllowFlight(false);
        return true;
    }

    int hoverCorrections() {
        return hoverCorrections;
    }

    @Override
    public void onRightClick(Player player) {
        if (player.getInventory().getHeldItemSlot() != SLOT_RESTORE) {
            return;
        }
        int left = restoresLeft.getOrDefault(player.getUniqueId(), 0);
        if (left <= 0) {
            return;
        }
        Location loc = player.getLocation();
        int restored = 0;
        for (int layerIndex = 0; layerIndex < grid.layers().size(); layerIndex++) {
            Cuboid layer = grid.layers().get(layerIndex);
            if (layer.maxY() >= loc.getY()) {
                continue;
            }
            int cx = loc.getBlockX();
            int cz = loc.getBlockZ();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (grid.restore(cx + dx, layer.maxY(), cz + dz)) {
                        ctx.blocks().restore(cx + dx, layer.maxY(), cz + dz);
                        restored++;
                    }
                }
            }
            break;
        }
        if (restored == 0) {
            player.sendActionBar(ctx.message("restore-nothing"));
            return;
        }
        restoresLeft.put(player.getUniqueId(), left - 1);
        consume(player, SLOT_RESTORE);
        ctx.sounds().playAt(ctx.viewers(), "hex.restore", loc);
        ctx.fx().critical(Particle.HAPPY_VILLAGER, loc, 12, 0.8, 0, null);
    }

    private static void consume(Player player, int slot) {
        ItemStack item = player.getInventory().getItem(slot);
        if (item == null) {
            return;
        }
        if (item.getAmount() <= 1) {
            player.getInventory().setItem(slot, null);
        } else {
            item.setAmount(item.getAmount() - 1);
        }
    }

    @Override
    public void onFallOut(Player player) {
        ctx.eliminate(player, "fell");
    }

    @Override
    public boolean showsOwnOvertimeBanner() {
        return true;
    }

    @Override
    public void onOvertime() {
        meltdown = true;
        SessionHud.title(ctx.viewers(), ctx.message("overtime-title"), ctx.message("overtime-subtitle"), 4, 40, 10);
        ctx.sounds().play(ctx.viewers(), SoundIds.OVERTIME);
        Effects.ring(ctx, ctx.center(), ctx.arena().innerRadius() * 0.8, Color.fromRGB(255, 80, 0), false);
    }

    @Override
    public double tieBreakScore(UUID playerId) {
        return -lowestLayer.getOrDefault(playerId, 0);
    }

    @Override
    public void eliminationEffect(Player player, Location at) {
        ctx.fx().cosmetic(Particle.FALLING_LAVA, at.clone().add(0, 2, 0), 10, 0.4, 0, null);
        ctx.sounds().playAt(ctx.viewers(), SoundIds.ELIMINATION, at);
    }

    @Override
    public void victoryEffect(Player winner) {
        Location at = winner.getLocation();
        Effects.beam(ctx, at, 8, Color.fromRGB(255, 180, 40), false);
        Effects.confetti(ctx, at.clone().add(0, 1.5, 0));
    }

    @Override
    public Component actionBar(Player player) {
        return ctx.message("actionbar", Messages.ph("jumps", jumpsLeft.getOrDefault(player.getUniqueId(), 0)),
                Messages.ph("restores", restoresLeft.getOrDefault(player.getUniqueId(), 0)));
    }

    @Override
    public List<Component> sidebar() {
        int topRemaining = grid.layers().isEmpty() ? 0 : grid.remaining(0);
        return List.of(ctx.message("sidebar-layers", Messages.ph("layers", grid.layers().size())),
                ctx.message("sidebar-top", Messages.ph("tiles", topRemaining)),
                ctx.message("sidebar-speed", Messages.ph("delay", TileGrid.crackDelay(ctx.gameTicks(), meltdown, tuning))));
    }

    TileGrid grid() {
        return grid;
    }
}
