package com.cuffcl.arcade.game.games.hotpotato;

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
import com.cuffcl.arcade.ui.menu.ItemBuilder;
import com.cuffcl.arcade.util.MathUtil;
import com.cuffcl.arcade.util.Ticks;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

/**
 * HOT POTATO: everyone starts stacked on one block, gets launched outward at GO and must pass
 * the potato by hitting another player before the fuse runs out.
 */
public final class HotPotatoGame extends ArcadeGame {

    public static final String ID = "hot_potato";
    private static final int ANGLE_SAMPLES = 32;
    static final Color ORANGE = Color.fromRGB(255, 140, 20);

    private enum Phase { WAITING, ROUND, INTERMISSION }

    /** Flight time of the GO launch; potatoes are assigned at GO but cannot be passed mid-air. */
    public static final int LAUNCH_TICKS = 12;

    private final HotPotatoTuning tuning;
    private final PotatoRules rules;
    private final Map<UUID, ItemDisplay> potatoDisplays = new HashMap<>();
    private final List<ItemDisplay> introOrbit = new ArrayList<>();
    private double[] safeRadius = new double[0];
    private Phase phase = Phase.WAITING;
    private int round;
    private long phaseEndsAt;
    private long landedAt = Long.MAX_VALUE;
    private boolean landingChecked;
    private int roundLength;
    private boolean suddenDeath;

    public HotPotatoGame(GameContext ctx) {
        super(ctx);
        this.tuning = ctx.tuning(HotPotatoTuning.class);
        this.rules = new PotatoRules(tuning);
    }

    public static GameDefinition definition() {
        return GameDefinition.builder(ID)
                .name("Hot Potato")
                .color("#ff9f1c")
                .icon(Material.BAKED_POTATO)
                .tagline("Pass the potato or explode.")
                .howToPlay("Hit a player to pass the potato", "Holding it at zero? BOOM", "No instant pass-backs")
                .typicalSeconds(180)
                .players(3, 40)
                .overtimeAfter(170)
                .weight(20)
                .arena(ArenaRequirements.builder().build())
                .tuning(HotPotatoTuning::load)
                .factory(HotPotatoGame::new)
                .build();
    }

    // ------------------------------------------------------------------ setup

    @Override
    public Location spawnLocation(Player player, int index, int total) {
        Location center = ctx.center();
        center.setYaw((float) (360.0 * index / Math.max(1, total)));
        center.setPitch(0f);
        return center;
    }

    @Override
    public void onArenaReady() {
        safeRadius = measureSafeRadius();
        stacked(true);
    }

    /** Players who have seen the big "you have the potato" title in this match. */
    private final Set<UUID> taught = new HashSet<>();

    /** Players hidden from each other while they all stand on the start block (UUIDs of everyone involved). */
    private final Set<UUID> stackedPlayers = new HashSet<>();

    /**
     * Everyone waits on the same block until GO, where each camera sits inside the other players' models
     * and their bodies fill the screen. Until the launch, participants are hidden from each other.
     */
    private void stacked(boolean hide) {
        List<Player> players = hide ? ctx.alive() : online(stackedPlayers);
        for (Player a : players) {
            for (Player b : players) {
                if (a != b) {
                    if (hide) {
                        a.hidePlayer(ctx.plugin(), b);
                    } else {
                        a.showPlayer(ctx.plugin(), b);
                    }
                }
            }
        }
        stackedPlayers.clear();
        if (hide) {
            players.forEach(p -> stackedPlayers.add(p.getUniqueId()));
        }
    }

    private static List<Player> online(Collection<UUID> ids) {
        List<Player> out = new ArrayList<>();
        for (UUID id : ids) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
                out.add(p);
            }
        }
        return out;
    }

    /** Whether the players are still hidden from each other on the start block (tests). */
    boolean stackHidden() {
        return !stackedPlayers.isEmpty();
    }

    /** Distance with continuous floor from the centre, per direction. */
    private double[] measureSafeRadius() {
        double[] result = new double[ANGLE_SAMPLES];
        Location c = ctx.center();
        World world = ctx.world();
        int floorY = c.getBlockY() - 1;
        double max = ctx.arena().innerRadius();
        for (int i = 0; i < ANGLE_SAMPLES; i++) {
            double angle = MathUtil.TAU * i / ANGLE_SAMPLES;
            double good = 0;
            for (double d = 0.5; d <= max; d += 0.5) {
                double x = c.getX() + Math.cos(angle) * d;
                double z = c.getZ() + Math.sin(angle) * d;
                if (ctx.arena().bounds().horizontalInset(x, z) < 1.0
                        || !world.getBlockAt((int) Math.floor(x), floorY, (int) Math.floor(z)).getType().isSolid()) {
                    break;
                }
                good = d;
            }
            result[i] = good;
        }
        return result;
    }

    @Override
    public CinematicScript introCinematic() {
        return HotPotatoIntro.script(ctx);
    }

    @Override
    public void onCountdown(int secondsLeft) {
        if (secondsLeft == 3) {
            Location c = ctx.center().add(0, 2.6, 0);
            for (int i = 0; i < 3; i++) {
                ItemDisplay orbit = ctx.entities().item(c, new ItemStack(Material.BAKED_POTATO),
                        Transforms.item(0.7f), d -> d.setTeleportDuration(3));
                if (orbit != null) {
                    introOrbit.add(orbit);
                }
            }
        }
        if (!introOrbit.isEmpty()) {
            ctx.sounds().play(ctx.viewers(), "potato.tick", 1.0f + (3 - secondsLeft) * 0.1f);
        }
    }

    // ------------------------------------------------------------------ flow

    @Override
    public void start() {
        for (ItemDisplay orbit : introOrbit) {
            ctx.entities().remove(orbit);
        }
        introOrbit.clear();
        stacked(false);
        launch();
        landedAt = ctx.gameTicks() + LAUNCH_TICKS;
        startRound(LAUNCH_TICKS);
    }

    private void launch() {
        List<Player> alive = ctx.alive();
        List<LaunchPlanner.Launch> plan = LaunchPlanner.plan(alive.size(), tuning.launchRadius(), safeRadius, ctx.random());
        for (int i = 0; i < alive.size(); i++) {
            LaunchPlanner.Launch l = plan.get(i);
            alive.get(i).setVelocity(new Vector(l.vx(), LaunchPlanner.LIFT, l.vz()));
        }
        ctx.fx().critical(Particle.CLOUD, ctx.center().add(0, 0.5, 0), 30, 0.6, 0.15, null);
        ctx.sounds().playAt(ctx.viewers(), "blast.deflect_ring", ctx.center());
    }

    @Override
    public void tick() {
        long now = ctx.gameTicks();
        if (!landingChecked && now >= landedAt) {
            landingChecked = true;
            keepInsideArena();
        }
        switch (phase) {
            case WAITING -> {
                // nothing until GO
            }
            case ROUND -> tickRound(now);
            case INTERMISSION -> {
                if (now >= phaseEndsAt && !lastPlayerStanding()) {
                    startRound(0);
                }
            }
            default -> throw new IllegalStateException();
        }
    }

    private void keepInsideArena() {
        for (Player p : ctx.alive()) {
            Location loc = p.getLocation();
            if (ctx.arena().bounds().horizontalInset(loc.getX(), loc.getZ()) < 1.0) {
                ctx.teleport(p, ctx.center());
            }
        }
    }

    /** Starts a round; {@code extraTicks} lengthens the fuse (used for the launch at GO). */
    private void startRound(int extraTicks) {
        int alive = ctx.aliveCount();
        if (alive <= 1) {
            return;
        }
        round++;
        ctx.roundStarted(round);
        if (alive == 2 && !suddenDeath) {
            suddenDeath = true;
            ctx.enterOvertime();
            SessionHud.title(ctx.viewers(), ctx.message("sudden-death-title"), ctx.message("sudden-death-subtitle"), 4, 40, 10);
            ctx.sounds().play(ctx.viewers(), "potato.sudden_death");
        }
        int count = suddenDeath ? 1 : PotatoRules.potatoCount(alive, round, ctx.isOvertime(), tuning);
        List<UUID> ids = new ArrayList<>();
        for (Player p : ctx.alive()) {
            ids.add(p.getUniqueId());
        }
        for (UUID holder : rules.startRound(ids, count, ctx.random())) {
            Player p = ctx.participant(holder);
            if (p != null) {
                givePotato(p, true);
            }
        }
        roundLength = PotatoRules.roundTicks(alive, suddenDeath, ctx.isOvertime(), tuning) + extraTicks;
        phaseEndsAt = ctx.gameTicks() + roundLength;
        phase = Phase.ROUND;
        ctx.broadcast(ctx.message("round", Messages.ph("round", round), Messages.ph("potatoes", count),
                Messages.ph("time", Ticks.formatTenths(roundLength))));
    }

    private void tickRound(long now) {
        long remaining = phaseEndsAt - now;
        int interval = remaining > 100 ? 20 : remaining > 40 ? 10 : 5;
        if (remaining % interval == 0 && remaining > 0) {
            float pitch = (float) (1.0 + (1.0 - remaining / (double) Math.max(1, roundLength)) * 0.8);
            ctx.sounds().play(ctx.viewers(), "potato.tick", pitch);
        }
        if (now % 4 == 0) {
            for (UUID id : rules.holders()) {
                Player p = ctx.participant(id);
                if (p == null) {
                    continue;
                }
                Location feet = p.getLocation();
                ctx.fx().cosmetic(Particle.DUST, feet.clone().add(0, 0.2, 0), 6, 0.3, 0.1, 0.3, 0,
                        SessionFx.dust(ORANGE, 1.1f));
                ctx.fx().cosmetic(Particle.SMALL_FLAME, feet.clone().add(0, 1.0, 0), 2, 0.2, 0.3, 0.2, 0.01, null);
                ctx.fx().critical(Particle.DUST, feet.clone().add(0, 2.6, 0), 1, 0.05, 0,
                        SessionFx.dust(Color.fromRGB(255, 60, 20), 1.6f));
            }
        }
        if (now % 20 == 0) {
            for (ItemDisplay display : potatoDisplays.values()) {
                Transforms.animate(display, Transforms.item(0.8f, (float) ((now / 20 % 4) * Math.PI / 2)), 20);
            }
        }
        if (remaining <= 0) {
            explodeHolders();
        }
    }

    private void explodeHolders() {
        for (UUID id : rules.explode()) {
            Player p = ctx.participant(id);
            removePotato(id, p);
            if (p == null) {
                continue;
            }
            Location at = p.getLocation().add(0, 1, 0);
            Effects.explosion(ctx, at, "potato.explode");
            for (Player other : ctx.alive()) {
                if (!other.equals(p) && other.getLocation().distanceSquared(at) < 3.5 * 3.5) {
                    Effects.knockback(other, at, tuning.explosionKnockback(), 0.35);
                }
            }
            ctx.eliminate(p, "exploded");
        }
        phase = Phase.INTERMISSION;
        phaseEndsAt = ctx.gameTicks() + tuning.intermissionTicks();
    }

    // ------------------------------------------------------------------ potato visuals

    private ItemStack potatoItem() {
        return ItemBuilder.of(Material.BAKED_POTATO).name(ctx.message("potato-item")).glow(true).build();
    }

    private void givePotato(Player player, boolean announce) {
        ItemStack item = potatoItem();
        for (int slot = 0; slot < 9; slot++) {
            player.getInventory().setItem(slot, item);
        }
        player.getInventory().setHelmet(new ItemStack(Material.TNT));
        ctx.hud().glow(player, SessionHud.Glow.GOLD);
        ItemDisplay display = ctx.entities().item(player.getLocation().add(0, 2.2, 0), new ItemStack(Material.BAKED_POTATO),
                Transforms.item(0.8f), d -> d.setBrightness(new Display.Brightness(15, 15)));
        if (display != null) {
            player.addPassenger(display);
            potatoDisplays.put(player.getUniqueId(), display);
        }
        if (announce) {
            // the big title teaches it once; after that it would cover the player you are chasing,
            // so later catches say it smaller, under the crosshair
            if (taught.add(player.getUniqueId())) {
                SessionHud.title(player, ctx.message("you-have"), ctx.message("you-have-sub"), 0, 30, 6);
            } else {
                SessionHud.title(player, Component.empty(), ctx.message("you-have"), 0, 20, 4);
            }
            ctx.sounds().play(player, "potato.receive");
        }
    }

    private void removePotato(UUID id, Player player) {
        ItemDisplay display = potatoDisplays.remove(id);
        if (display != null) {
            if (player != null) {
                player.removePassenger(display);
            }
            ctx.entities().remove(display);
        }
        if (player != null) {
            player.getInventory().clear();
            ctx.hud().glow(player, SessionHud.Glow.NONE);
        }
    }

    // ------------------------------------------------------------------ input

    @Override
    public void onAttack(Player attacker, Player victim) {
        if (phase != Phase.ROUND || ctx.gameTicks() < landedAt) {
            return;
        }
        int antiReturn = suddenDeath ? tuning.suddenDeathAntiReturnTicks() : tuning.antiReturnTicks();
        PotatoRules.PassResult result = rules.pass(attacker.getUniqueId(), victim.getUniqueId(),
                ctx.isAlive(victim), ctx.gameTicks(), antiReturn);
        switch (result) {
            case PASSED -> {
                removePotato(attacker.getUniqueId(), attacker);
                givePotato(victim, true);
                ctx.sounds().play(attacker, "potato.pass");
                ctx.fx().critical(Particle.FLAME, victim.getLocation().add(0, 1.2, 0), 10, 0.3, 0.03, null);
                // one short orange streak from thrower to catcher shows where the potato went
                ctx.fx().line(attacker.getLocation().add(0, 1.2, 0), victim.getLocation().add(0, 1.2, 0), 0.45,
                        Particle.DUST, SessionFx.dust(ORANGE, 0.9f), false);
                ctx.broadcast(ctx.message("passed", Messages.ph("from", attacker.getName()),
                        Messages.ph("to", victim.getName())));
            }
            case ANTI_RETURN -> attacker.sendActionBar(ctx.message("no-return"));
            default -> {
                // Not a holder or target already holds: a harmless tap.
            }
        }
    }

    @Override
    public void onLeave(UUID playerId) {
        if (stackedPlayers.remove(playerId)) {
            // whoever leaves before GO sees everyone again, and is seen
            Player leaver = Bukkit.getPlayer(playerId);
            if (leaver != null) {
                for (Player other : online(stackedPlayers)) {
                    leaver.showPlayer(ctx.plugin(), other);
                    other.showPlayer(ctx.plugin(), leaver);
                }
            }
        }
        ItemDisplay display = potatoDisplays.remove(playerId);
        if (display != null) {
            ctx.entities().remove(display);
        }
        if (phase != Phase.ROUND) {
            return;
        }
        List<UUID> alive = new ArrayList<>();
        for (Player p : ctx.alive()) {
            alive.add(p.getUniqueId());
        }
        UUID next = rules.reassign(playerId, alive, ctx.random());
        if (next != null) {
            Player p = ctx.participant(next);
            if (p != null) {
                givePotato(p, true);
            }
        }
    }

    @Override
    public void onEliminated(Player player) {
        removePotato(player.getUniqueId(), player);
        if (rules.holds(player.getUniqueId())) {
            onLeave(player.getUniqueId());
        }
    }

    @Override
    public void onFallOut(Player player) {
        if (rules.holds(player.getUniqueId())) {
            Location at = player.getLocation();
            Effects.explosion(ctx, at, "potato.explode");
        }
        ctx.eliminate(player, "fell");
    }

    // ------------------------------------------------------------------ presentation

    @Override
    public boolean usesTimedOvertime() {
        return true;
    }

    @Override
    public boolean showsOwnOvertimeBanner() {
        return true;
    }

    @Override
    public void onOvertime() {
        if (!suddenDeath) {
            SessionHud.title(ctx.viewers(), ctx.message("overtime-title"), ctx.message("overtime-subtitle"), 4, 40, 10);
            ctx.sounds().play(ctx.viewers(), SoundIds.OVERTIME);
        }
    }

    @Override
    public void eliminationEffect(Player player, Location at) {
        ctx.fx().cosmetic(Particle.LARGE_SMOKE, at.clone().add(0, 1, 0), 12, 0.4, 0.05, null);
        ctx.sounds().playAt(ctx.viewers(), SoundIds.ELIMINATION, at);
    }

    @Override
    public void victoryEffect(Player winner) {
        Location base = winner.getLocation().add(0, 1.2, 0);
        List<ItemDisplay> orbit = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            ItemDisplay d = ctx.entities().item(base, new ItemStack(Material.BAKED_POTATO), Transforms.item(0.6f),
                    e -> e.setTeleportDuration(2));
            if (d != null) {
                orbit.add(d);
            }
        }
        int[] step = {0};
        var handle = ctx.tasks().repeat(1, 2, () -> {
            step[0]++;
            for (int i = 0; i < orbit.size(); i++) {
                double angle = step[0] * 0.35 + MathUtil.TAU * i / orbit.size();
                orbit.get(i).teleport(base.clone().add(Math.cos(angle) * 1.2, 0.3 * Math.sin(step[0] * 0.3), Math.sin(angle) * 1.2));
            }
            if (step[0] % 5 == 0) {
                ctx.sounds().play(ctx.viewers(), "potato.tick", 1.2f + step[0] * 0.02f);
            }
        });
        ctx.tasks().later(40, () -> {
            handle.cancel();
            orbit.forEach(ctx.entities()::remove);
            ctx.fx().critical(Particle.EXPLOSION, base, 1, 0.2, 0, null);
            Effects.confetti(ctx, base);
        });
    }

    @Override
    public Component actionBar(Player player) {
        long remaining = Math.max(0, phaseEndsAt - ctx.gameTicks());
        if (phase != Phase.ROUND) {
            return ctx.message("actionbar-wait");
        }
        if (rules.holds(player.getUniqueId())) {
            return ctx.message("actionbar-holder", Messages.ph("time", Ticks.formatTenths(remaining)));
        }
        return ctx.message("actionbar-safe", Messages.ph("potatoes", rules.holders().size()),
                Messages.ph("time", Ticks.formatTenths(remaining)));
    }

    @Override
    public List<Component> sidebar() {
        long remaining = phase == Phase.ROUND ? Math.max(0, phaseEndsAt - ctx.gameTicks()) : 0;
        return List.of(
                ctx.message("sidebar-round", Messages.ph("round", round)),
                ctx.message("sidebar-potatoes", Messages.ph("potatoes", rules.holders().size())),
                ctx.message("sidebar-fuse", Messages.ph("time", Ticks.formatTenths(remaining))));
    }

    @Override
    public void cleanup() {
        stacked(false);
        for (Map.Entry<UUID, ItemDisplay> e : potatoDisplays.entrySet()) {
            Player p = ctx.participant(e.getKey());
            if (p != null) {
                p.removePassenger(e.getValue());
            }
        }
        potatoDisplays.clear();
    }

    PotatoRules rules() {
        return rules;
    }
}
