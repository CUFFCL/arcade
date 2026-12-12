package com.cuffcl.arcade.game.games.pulsetiles;

import com.cuffcl.arcade.animation.Effects;
import com.cuffcl.arcade.animation.Transforms;
import com.cuffcl.arcade.arena.ArenaRequirements;
import com.cuffcl.arcade.cinematic.CinematicScript;
import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.fx.SessionFx;
import com.cuffcl.arcade.fx.SoundIds;
import com.cuffcl.arcade.game.ArcadeGame;
import com.cuffcl.arcade.game.ColorZone;
import com.cuffcl.arcade.game.GameContext;
import com.cuffcl.arcade.game.GameDefinition;
import com.cuffcl.arcade.session.SessionHud;
import com.cuffcl.arcade.ui.menu.ItemBuilder;
import com.cuffcl.arcade.util.Cuboid;
import com.cuffcl.arcade.util.Ticks;
import com.cuffcl.arcade.util.Vec3;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

/** PULSE TILES: stand on the called colour before every other tile drops away. */
public final class PulseTilesGame extends ArcadeGame {

    public static final String ID = "pulse_tiles";
    private static final int BLOCKS_PER_TICK = 1500;
    private static final int MAX_LABELS = 24;

    private enum Phase { SHUFFLE, REVEAL, DROP, PAUSE, BLACKOUT }

    private record BlockChange(int x, int y, int z, Material material, boolean temporary) { }

    private final PulseTuning tuning;
    final Map<ColorZone, List<Cuboid>> tiles = new EnumMap<>(ColorZone.class);
    final List<ColorZone> available = new ArrayList<>();
    private final List<ColorZone> blackout = new ArrayList<>();
    private final Map<ColorZone, List<TextDisplay>> labels = new EnumMap<>(ColorZone.class);
    private final Deque<BlockChange> dropQueue = new ArrayDeque<>();
    private final List<int[]> dropped = new ArrayList<>();
    private Phase phase = Phase.PAUSE;
    private ColorZone target;
    private int round;
    /** Height of a colour label above the tile block. */
    static final double LABEL_HEIGHT = 3.6;
    /** Rounds played in the Final Pulse so far. */
    private int finalRounds;
    private long phaseEndsAt;
    private int revealLength;
    private boolean finalPulse;
    /** Hotbar slot of the push item. */
    static final int PUSH_SLOT = 4;
    private static final Set<String> WARNED_ARENAS = ConcurrentHashMap.newKeySet();
    private PushAbility push;
    /** Players whose push is cooling down, so "PUSH READY" is announced exactly once. */
    private final Set<UUID> pushCooling = new HashSet<>();

    public PulseTilesGame(GameContext ctx) {
        super(ctx);
        this.tuning = ctx.tuning(PulseTuning.class);
        for (ColorZone c : ColorZone.values()) {
            List<Cuboid> regions = ctx.arena().regions(c.tileKey());
            if (!regions.isEmpty()) {
                tiles.put(c, regions);
                available.add(c);
            }
        }
        warnOfMissingColours();
    }

    /**
     * An arena made for an older map (Prism Lab 03 once had five colours) still plays, so nothing would
     * tell the server that the other colours never appear. Said once per arena per server run.
     */
    /** For tests: the warning is once per server run. */
    public static void forgetColourWarnings() {
        WARNED_ARENAS.clear();
    }

    private void warnOfMissingColours() {
        List<String> missing = new ArrayList<>();
        for (ColorZone c : ColorZone.values()) {
            if (!tiles.containsKey(c)) {
                missing.add(c.name());
            }
        }
        if (!missing.isEmpty() && WARNED_ARENAS.add(ctx.arena().id())) {
            Logger.getLogger("Arcade").warning("Pulse Tiles arena " + ctx.arena().id() + " has "
                    + tiles.size() + " of " + ColorZone.values().length + " colours (missing " + String.join(", ", missing)
                    + "). To use all of them, paste maps/pulse_tiles/pulse_tiles_01.schem and run its setup again.");
        }
    }

    public static GameDefinition definition() {
        ArenaRequirements.Builder req = ArenaRequirements.builder();
        ColorZone.tileFeatures(8, "At least 3 colours are needed in total; press NEXT to skip unused colours.").forEach(req::feature);
        req.check(d -> ColorZone.requireColors(d, 3));
        return GameDefinition.builder(ID)
                .name("Pulse Tiles")
                .color("#36d1dc")
                .icon(Material.LIME_CONCRETE)
                .tagline("Find the colour before the floor drops.")
                .howToPlay("Stand on the colour that is called", "Every other tile drops away", "Rounds get faster")
                .typicalSeconds(180)
                .players(2, 60)
                .overtimeAfter(150)
                .weight(10)
                .arena(req.build())
                .tuning(PulseTuning::load)
                .factory(PulseTilesGame::new)
                .build();
    }

    @Override
    public void prepare() {
        for (List<Cuboid> regions : tiles.values()) {
            regions.forEach(ctx.blocks()::protect);
        }
    }

    @Override
    public Location spawnLocation(Player player, int index, int total) {
        if (!ctx.arena().spawns().isEmpty() || available.isEmpty()) {
            return super.spawnLocation(player, index, total);
        }
        ColorZone color = available.get(index % available.size());
        List<Cuboid> regions = tiles.get(color);
        Cuboid c = regions.get((index / available.size()) % regions.size());
        double x = c.minX() + 0.5 + ctx.random().nextInt(c.sizeX());
        double z = c.minZ() + 0.5 + ctx.random().nextInt(c.sizeZ());
        Location loc = new Location(ctx.world(), x, c.maxY() + 1, z);
        loc.setYaw(ctx.random().nextInt(4) * 90f);
        return loc;
    }

    @Override
    public void onArenaReady() {
        int count = 0;
        for (ColorZone c : available) {
            List<TextDisplay> list = new ArrayList<>();
            for (Cuboid region : tiles.get(c)) {
                if (count++ >= MAX_LABELS) {
                    break;
                }
                Vec3 mid = region.center();
                // Above the head of a player standing on the tile (feet at maxY + 1, eyes 1.62 higher); a label at
                // eye height would fill the screen of everyone standing on that colour.
                TextDisplay label = ctx.entities().text(new Location(ctx.world(), mid.x(), region.maxY() + LABEL_HEIGHT, mid.z()),
                        c.display(), d -> d.setTransformation(Transforms.item(1.6f)));
                if (label != null) {
                    list.add(label);
                }
            }
            labels.put(c, list);
        }
    }

    @Override
    public CinematicScript introCinematic() {
        return PulseTilesIntro.script(ctx, this);
    }

    void cycleLabels(boolean highlight) {
        for (Map.Entry<ColorZone, List<TextDisplay>> e : labels.entrySet()) {
            for (TextDisplay label : e.getValue()) {
                label.text(highlight ? Component.text("▶ ").append(e.getKey().display()).append(Component.text(" ◀"))
                        : e.getKey().display());
            }
        }
    }

    // ------------------------------------------------------------------ flow

    @Override
    public void start() {
        if (tuning.push()) {
            push = new PushAbility(tuning.pushCooldownSeconds() * 20);
            for (Player p : ctx.alive()) {
                p.getInventory().setItem(PUSH_SLOT, pushItem());
            }
        }
        nextRound();
    }

    // ------------------------------------------------------------------ push ability

    private ItemStack pushItem() {
        return ItemBuilder.of(Material.BREEZE_ROD)
                .name(ctx.message("push-item"))
                .lore(ctx.messages().lines("games.pulse_tiles.push-item-lore",
                        Messages.ph("seconds", tuning.pushCooldownSeconds())))
                .glow(true).build();
    }

    private boolean holdsPush(Player player) {
        return push != null && player.getInventory().getHeldItemSlot() == PUSH_SLOT
                && player.getInventory().getItem(PUSH_SLOT) != null
                && player.getInventory().getItem(PUSH_SLOT).getType() == Material.BREEZE_ROD;
    }

    @Override
    public void onAttack(Player attacker, Player victim) {
        if (holdsPush(attacker)) {
            tryPush(attacker, victim);
        }
    }

    @Override
    public void onRightClick(Player player) {
        if (!holdsPush(player)) {
            return;
        }
        Player target = aimedPlayer(player, tuning.pushRange());
        if (target == null) {
            player.sendActionBar(ctx.message("push-miss"));
            return;
        }
        tryPush(player, target);
    }

    /** The alive player closest to the centre of the pusher's view within range and a 35 degree cone. */
    private Player aimedPlayer(Player from, double range) {
        Location eye = from.getEyeLocation();
        Vector look = eye.getDirection().setY(0);
        if (look.lengthSquared() < 1.0E-6) {
            return null;
        }
        look.normalize();
        Player best = null;
        double bestAngle = Math.toRadians(35);
        for (Player other : ctx.alive()) {
            if (other.equals(from)) {
                continue;
            }
            Vector to = other.getLocation().toVector().subtract(from.getLocation().toVector()).setY(0);
            double distance = to.length();
            if (distance > range || distance < 1.0E-3
                    || Math.abs(other.getLocation().getY() - from.getLocation().getY()) > 2.0) {
                continue;
            }
            double angle = look.angle(to.normalize());
            if (angle < bestAngle) {
                best = other;
                bestAngle = angle;
            }
        }
        return best;
    }

    private void tryPush(Player pusher, Player victim) {
        long now = ctx.gameTicks();
        if (!push.use(pusher.getUniqueId(), now)) {
            pusher.sendActionBar(ctx.message("push-cooldown",
                    Messages.ph("seconds", push.secondsLeft(pusher.getUniqueId(), now))));
            ctx.sounds().play(pusher, "ui.error");
            return;
        }
        Location from = pusher.getLocation();
        Location to = victim.getLocation();
        Vector facing = from.getDirection();
        double[] v = PushAbility.knockback(from.getX(), from.getZ(), to.getX(), to.getZ(), tuning.pushStrength(),
                tuning.pushLift(), facing.getX(), facing.getZ());
        // knockback only: the hit itself was cancelled, so no damage is dealt
        victim.setVelocity(new Vector(v[0], v[1], v[2]));
        pusher.setCooldown(Material.BREEZE_ROD, push.cooldownTicks());
        pushCooling.add(pusher.getUniqueId());
        Location at = to.clone().add(0, 1.0, 0);
        ctx.sounds().playAt(ctx.viewers(), "pulse.push", at);
        ctx.fx().important(Particle.GUST, at, 1, 0.0, 0.0, null);
        ctx.fx().cosmetic(Particle.CLOUD, at, 8, 0.25, 0.08, null);
        victim.sendActionBar(ctx.message("pushed-by", Messages.ph("player", pusher.getName())));
        pusher.sendActionBar(ctx.message("push-used", Messages.ph("seconds", tuning.pushCooldownSeconds())));
    }

    /** Announces "PUSH READY" once per cooldown, with a sound only the owner hears. */
    private void tickPush(long now) {
        if (push == null || pushCooling.isEmpty() || now % 5 != 0) {
            return;
        }
        var it = pushCooling.iterator();
        while (it.hasNext()) {
            UUID id = it.next();
            if (!push.ready(id, now)) {
                continue;
            }
            it.remove();
            Player p = ctx.participant(id);
            if (p != null && ctx.isAlive(p)) {
                ctx.sounds().play(p, "pulse.push-ready");
                p.sendActionBar(ctx.message("push-ready"));
            }
        }
    }

    /** Push status for the action bar: "PUSH READY" or "PUSH: 29s". */
    private Component pushStatus(Player player) {
        if (push == null) {
            return Component.empty();
        }
        int left = push.secondsLeft(player.getUniqueId(), ctx.gameTicks());
        return left == 0 ? ctx.message("push-status-ready") : ctx.message("push-status-cooling", Messages.ph("seconds", left));
    }

    private void nextRound() {
        round++;
        ctx.roundStarted(round);
        target = PulseRules.chooseTarget(available, target, ctx.random());
        revealLength = finalPulse ? PulseRules.finalRevealTicks(finalRounds++, tuning) : PulseRules.revealTicks(round, false, tuning);
        if (tuning.shuffle() && !finalPulse && round > 1) {
            phase = Phase.SHUFFLE;
            phaseEndsAt = ctx.gameTicks() + tuning.shuffleTicks();
        } else {
            reveal();
        }
    }

    private void reveal() {
        phase = Phase.REVEAL;
        phaseEndsAt = ctx.gameTicks() + revealLength;
        Component title = ctx.message("find", Messages.comp("zone", target.display()));
        SessionHud.title(ctx.viewers(), title, ctx.message("reveal-sub", Messages.ph("time",
                Ticks.formatTenths(revealLength))), 0, revealLength + 6, 4);
        ctx.sounds().play(ctx.viewers(), "pulse.reveal");
        for (Map.Entry<ColorZone, List<TextDisplay>> e : labels.entrySet()) {
            boolean isTarget = e.getKey() == target;
            for (TextDisplay label : e.getValue()) {
                label.text(isTarget ? Component.text("▶ ").append(e.getKey().display()).append(Component.text(" ◀"))
                        : e.getKey().display().color(NamedTextColor.DARK_GRAY));
            }
        }
        for (Player p : ctx.viewers()) {
            ctx.hud().showBossBar(p);
        }
    }

    @Override
    public void tick() {
        tickPush(ctx.gameTicks());
        long now = ctx.gameTicks();
        processDropQueue();
        switch (phase) {
            case SHUFFLE -> {
                if (now % 2 == 0) {
                    ColorZone fake = available.get((int) (now / 2 % available.size()));
                    SessionHud.title(ctx.viewers(), ctx.message("shuffle", Messages.comp("zone",
                            Component.text(fake.symbol() + " ???", fake.textColor()))), Component.empty(), 0, 4, 0);
                    ctx.sounds().play(ctx.viewers(), "pulse.shuffle", 1.0f + (now % 8) * 0.05f);
                }
                if (now >= phaseEndsAt) {
                    reveal();
                }
            }
            case REVEAL -> {
                long remaining = phaseEndsAt - now;
                ctx.hud().bossBar(ctx.message("bossbar", Messages.comp("zone", target.display()),
                                Messages.ph("time", Ticks.formatTenths(remaining))),
                        revealLength == 0 ? 0 : remaining / (float) revealLength, BossBar.Color.WHITE);
                if (remaining > 0 && remaining % 20 == 0) {
                    ctx.sounds().play(ctx.viewers(), "pulse.countdown", 1.0f + (3 - Math.min(3, remaining / 20)) * 0.15f);
                }
                if (now % 5 == 0) {
                    highlightTarget();
                }
                if (remaining <= 0) {
                    drop();
                }
            }
            case DROP -> {
                if (now >= phaseEndsAt) {
                    restoreTiles();
                    phase = Phase.PAUSE;
                    phaseEndsAt = now + tuning.pauseTicks();
                }
            }
            case PAUSE -> {
                if (now >= phaseEndsAt && !lastPlayerStanding()) {
                    nextRound();
                }
            }
            case BLACKOUT -> {
                if (now >= phaseEndsAt) {
                    for (ColorZone c : blackout) {
                        for (Cuboid region : tiles.get(c)) {
                            queueRegion(region, Material.AIR, false);
                        }
                    }
                    phase = Phase.PAUSE;
                    phaseEndsAt = now + tuning.pauseTicks();
                }
            }
            default -> throw new IllegalStateException();
        }
    }

    private void highlightTarget() {
        for (Cuboid region : tiles.get(target)) {
            Vec3 mid = region.center();
            ctx.fx().cosmetic(Particle.DUST, new Location(ctx.world(), mid.x(), region.maxY() + 1.2, mid.z()), 6,
                    region.sizeX() / 3.0, 0.1, region.sizeZ() / 3.0, 0, SessionFx.dust(target.color(), 1.4f));
        }
    }

    private void drop() {
        for (Player p : ctx.viewers()) {
            ctx.hud().hideBossBar(p);
        }
        List<Player> doomed = new ArrayList<>();
        for (Player p : ctx.alive()) {
            Location loc = p.getLocation();
            if (!PulseRules.isSafe(new Vec3(loc.getX(), loc.getY(), loc.getZ()), target, tiles)) {
                doomed.add(p);
            }
        }
        for (ColorZone c : available) {
            if (c == target) {
                continue;
            }
            for (Cuboid region : tiles.get(c)) {
                queueRegion(region, Material.AIR, true);
            }
        }
        ctx.sounds().play(ctx.viewers(), "pulse.drop");
        for (Player p : ctx.alive()) {
            if (!doomed.contains(p)) {
                ctx.sounds().play(p, "pulse.safe");
            }
        }
        for (Player p : doomed) {
            ctx.eliminate(p, "wrong-tile");
        }
        phase = Phase.DROP;
        phaseEndsAt = ctx.gameTicks() + tuning.dropTicks();
    }

    private void queueRegion(Cuboid region, Material material, boolean temporary) {
        for (int y = region.minY(); y <= region.maxY(); y++) {
            for (int z = region.minZ(); z <= region.maxZ(); z++) {
                for (int x = region.minX(); x <= region.maxX(); x++) {
                    dropQueue.add(new BlockChange(x, y, z, material, temporary));
                }
            }
        }
    }

    private void processDropQueue() {
        int n = 0;
        while (!dropQueue.isEmpty() && n++ < BLOCKS_PER_TICK) {
            BlockChange change = dropQueue.poll();
            Block block = ctx.world().getBlockAt(change.x(), change.y(), change.z());
            if (block.getType() == change.material()) {
                continue;
            }
            if (n % 40 == 0 && change.material().isAir()) {
                ctx.fx().cosmetic(Particle.BLOCK, block.getLocation().add(0.5, 0.5, 0.5), 3, 0.3, 0.05,
                        block.getBlockData());
            }
            ctx.blocks().setType(change.x(), change.y(), change.z(), change.material());
            if (change.temporary()) {
                dropped.add(new int[] {change.x(), change.y(), change.z()});
            }
        }
    }

    private void restoreTiles() {
        dropQueue.removeIf(BlockChange::temporary);
        for (int[] pos : dropped) {
            ctx.blocks().restore(pos[0], pos[1], pos[2]);
        }
        dropped.clear();
        ctx.sounds().play(ctx.viewers(), "pulse.restore");
    }

    @Override
    public void onOvertime() {
        finalPulse = true;
        if (available.size() > tuning.finalColors()) {
            if (phase == Phase.DROP) {
                // the blackout replaces the rest of this phase, so the fallen floor comes back now
                restoreTiles();
            }
            // never the colour that was just called: players are running to it, and it has to hold them
            ColorZone called = phase == Phase.SHUFFLE || phase == Phase.REVEAL ? target : null;
            List<ColorZone> keep = PulseRules.finalColors(available, tuning.finalColors(), called, ctx.random());
            for (ColorZone c : new ArrayList<>(available)) {
                if (!keep.contains(c)) {
                    blackout.add(c);
                    for (Cuboid region : tiles.get(c)) {
                        queueRegion(region, Material.BLACK_CONCRETE, false);
                    }
                    for (TextDisplay label : labels.getOrDefault(c, List.of())) {
                        label.text(ctx.message("blackout-label"));
                    }
                }
            }
            available.retainAll(keep);
            if (phase == Phase.PAUSE || phase == Phase.DROP) {
                phase = Phase.BLACKOUT;
                phaseEndsAt = ctx.gameTicks() + tuning.blackoutWarningTicks();
            } else {
                ctx.tasks().later(tuning.blackoutWarningTicks(), () -> {
                    for (ColorZone c : blackout) {
                        for (Cuboid region : tiles.get(c)) {
                            queueRegion(region, Material.AIR, false);
                        }
                    }
                });
            }
            ctx.broadcast(ctx.message("blackout-warning"));
        }
    }

    String phaseName() {
        return phase == null ? "" : phase.name();
    }

    ColorZone called() {
        return target;
    }

    List<ColorZone> availableColours() {
        return available;
    }

    List<Cuboid> tilesOf(ColorZone colour) {
        return tiles.get(colour);
    }

    int round() {
        return round;
    }

    @Override
    public void eliminationEffect(Player player, Location at) {
        ctx.fx().cosmetic(Particle.BLOCK, at.clone().add(0, 0.2, 0), 30, 0.5, 0.1,
                Material.BLACK_CONCRETE.createBlockData());
        ctx.sounds().playAt(ctx.viewers(), SoundIds.ELIMINATION, at);
    }

    @Override
    public void victoryEffect(Player winner) {
        Location at = winner.getLocation();
        for (int i = 0; i < 3; i++) {
            int ring = i;
            ctx.tasks().later(i * 8L, () -> Effects.ring(ctx, at.clone().add(0, 0.2, 0), 1 + ring * 1.2,
                    Color.fromRGB(255, 215, 0), false));
        }
        Effects.confetti(ctx, at.clone().add(0, 1.5, 0));
    }

    @Override
    public void onLeave(UUID playerId) {
        pushCooling.remove(playerId);
        if (push != null) {
            push.forget(playerId);
        }
    }

    @Override
    public void onEliminated(Player player) {
        removePush(player);
    }

    private void removePush(Player player) {
        ItemStack held = player.getInventory().getItem(PUSH_SLOT);
        if (held != null && held.getType() == Material.BREEZE_ROD) {
            player.getInventory().setItem(PUSH_SLOT, null);
        }
        pushCooling.remove(player.getUniqueId());
    }

    @Override
    public Component actionBar(Player player) {
        if (phase != Phase.REVEAL || target == null) {
            return ctx.message("actionbar-wait", Messages.ph("round", round)).append(pushStatus(player));
        }
        Location loc = player.getLocation();
        boolean safe = PulseRules.isSafe(new Vec3(loc.getX(), loc.getY(), loc.getZ()), target, tiles);
        return ctx.message(safe ? "actionbar-safe" : "actionbar-move", Messages.comp("zone", target.display()))
                .append(pushStatus(player));
    }

    @Override
    public List<Component> sidebar() {
        return List.of(ctx.message("sidebar-round", Messages.ph("round", round)),
                ctx.message("sidebar-speed", Messages.ph("time", Ticks.formatTenths(revealLength))),
                ctx.message("sidebar-colors", Messages.ph("colors", available.size())));
    }
}
