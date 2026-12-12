package com.cuffcl.arcade.game.games.timebomb;

import com.cuffcl.arcade.animation.Effects;
import com.cuffcl.arcade.animation.Transforms;
import com.cuffcl.arcade.arena.ArenaFeature;
import com.cuffcl.arcade.arena.ArenaPoint;
import com.cuffcl.arcade.arena.ArenaRequirements;
import com.cuffcl.arcade.cinematic.CinematicScript;
import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.fx.SessionFx;
import com.cuffcl.arcade.game.ArcadeGame;
import com.cuffcl.arcade.game.GameContext;
import com.cuffcl.arcade.game.GameDefinition;
import com.cuffcl.arcade.session.SessionHud;
import com.cuffcl.arcade.util.Cuboid;
import com.cuffcl.arcade.util.Ticks;
import com.cuffcl.arcade.util.Vec3;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;

/** TIME BOMB: your personal timer is ticking. Grab fragments, steal seconds, outlast everyone. */
public final class TimeBombGame extends ArcadeGame {

    public static final String ID = "time_bomb";
    private static final String FRAGMENTS = "fragments";
    private static final Color GOLD = Color.fromRGB(255, 210, 60);

    private static final class Fragment {
        final Vec3 position;
        final ItemDisplay display;
        final long expiresAt;

        Fragment(Vec3 position, ItemDisplay display, long expiresAt) {
            this.position = position;
            this.display = display;
            this.expiresAt = expiresAt;
        }
    }

    private record Hazard(Vec3 center, long until, BlockDisplay marker) { }

    private final TimeBombTuning tuning;
    private final TimeBombClock clock;
    final List<Vec3> spots = new ArrayList<>();
    private final List<Fragment> fragments = new ArrayList<>();
    private final List<Hazard> hazards = new ArrayList<>();
    private final Map<UUID, Long> nextTick = new HashMap<>();
    private ItemDisplay bigClock;
    private TextDisplay bigText;
    private long nextFragmentAt;
    private long nextHazardAt;
    private long overtimeStart = -1;

    public TimeBombGame(GameContext ctx) {
        super(ctx);
        this.tuning = ctx.tuning(TimeBombTuning.class);
        this.clock = new TimeBombClock(tuning);
    }

    public static GameDefinition definition() {
        return GameDefinition.builder(ID)
                .name("Time Bomb")
                .color("#ffd23c")
                .icon(Material.CLOCK)
                .tagline("Your time is running out.")
                .howToPlay("Your timer drains every second", "Grab clock fragments for +3s",
                        "Hit players to steal time (with cooldowns)")
                .typicalSeconds(180)
                .players(2, 50)
                .overtimeAfter(160)
                .weight(5)
                .arena(ArenaRequirements.builder()
                        .feature(ArenaFeature.points(FRAGMENTS, 0, 64, "Fragment spots",
                                "Optional: spots where time fragments may appear (default: anywhere on the floor)."))
                        .build())
                .tuning(TimeBombTuning::load)
                .factory(TimeBombGame::new)
                .build();
    }

    @Override
    public void onArenaReady() {
        for (ArenaPoint p : ctx.arena().points(FRAGMENTS)) {
            spots.add(p.vec());
        }
        if (spots.isEmpty()) {
            Cuboid b = ctx.arena().bounds();
            World world = ctx.world();
            int y = ctx.center().getBlockY() - 1;
            for (int x = b.minX() + 1; x < b.maxX(); x += 2) {
                for (int z = b.minZ() + 1; z < b.maxZ(); z += 2) {
                    if (world.getBlockAt(x, y, z).getType().isSolid() && !world.getBlockAt(x, y + 1, z).getType().isSolid()) {
                        spots.add(new Vec3(x + 0.5, y + 1, z + 0.5));
                    }
                }
            }
        }
        Location top = ctx.center().add(0, 6, 0);
        bigClock = ctx.entities().item(top, new ItemStack(Material.CLOCK), Transforms.item(4f),
                d -> d.setBrightness(new Display.Brightness(15, 15)));
        bigText = ctx.entities().text(top.clone().add(0, 2.6, 0), ctx.message("big-clock"),
                d -> d.setTransformation(Transforms.item(2f)));
    }

    @Override
    public CinematicScript introCinematic() {
        return TimeBombIntro.script(ctx, this);
    }

    void spinClock(int ticks, int quarterTurns) {
        if (bigClock != null && bigClock.isValid()) {
            Transforms.animate(bigClock, Transforms.item(4f, (float) (quarterTurns * Math.PI / 2)), ticks);
        }
    }

    @Override
    public void start() {
        for (Player p : ctx.alive()) {
            clock.join(p.getUniqueId());
        }
        nextFragmentAt = 10;
        nextHazardAt = tuning.hazardsAfterSeconds() * 20L;
    }

    @Override
    public void tick() {
        long now = ctx.gameTicks();
        Set<UUID> inHazard = new HashSet<>();
        for (Player p : ctx.alive()) {
            Location l = p.getLocation();
            for (Hazard h : hazards) {
                if (h.center().horizontalDistanceSquared(new Vec3(l.getX(), l.getY(), l.getZ()))
                        <= tuning.hazardRadius() * tuning.hazardRadius()) {
                    inHazard.add(p.getUniqueId());
                }
            }
        }
        double rate = TimeBombClock.drainRate(now, ctx.isOvertime(), overtimeStart < 0 ? 0 : now - overtimeStart, tuning);
        for (UUID expired : clock.drain(rate, inHazard, tuning.hazardMultiplier())) {
            Player p = ctx.participant(expired);
            if (p != null && ctx.isAlive(p)) {
                Effects.explosion(ctx, p.getLocation().add(0, 1, 0), "clock.zero");
                ctx.eliminate(p, "time-up");
            }
            clock.remove(expired);
        }
        tickSounds(now);
        tickFragments(now);
        tickHazards(now);
        if (now % 20 == 0) {
            spinClock(20, (int) (now / 20 % 4) + (ctx.isOvertime() ? 2 : 1));
        }
    }

    private void tickSounds(long now) {
        for (Player p : ctx.alive()) {
            double left = clock.remaining(p.getUniqueId());
            int interval = left > 200 ? 20 : left > 100 ? 10 : left > 40 ? 5 : 3;
            long due = nextTick.getOrDefault(p.getUniqueId(), 0L);
            if (now >= due) {
                ctx.sounds().play(p, "clock.tick", left > 100 ? 1.0f : 1.4f);
                nextTick.put(p.getUniqueId(), now + interval);
                // personal warnings on the same rhythm, never one loud clock per player for everyone
                if (left <= 60 && now % 20 < interval) {
                    ctx.sounds().play(p, "clock.danger");
                } else if (left <= 100 && left > 60 && now % 40 < interval) {
                    ctx.sounds().play(p, "clock.low");
                }
            }
        }
    }

    private void tickFragments(long now) {
        Iterator<Fragment> it = fragments.iterator();
        while (it.hasNext()) {
            Fragment f = it.next();
            if (now >= f.expiresAt) {
                ctx.entities().remove(f.display);
                it.remove();
                continue;
            }
            if (f.expiresAt - now < 40 && now % 6 == 0 && f.display != null) {
                f.display.setGlowing(!f.display.isGlowing());
            }
            if (now % 2 == 0) {
                Player taker = nearest(f.position);
                if (taker != null) {
                    clock.add(taker.getUniqueId(), tuning.fragmentSeconds() * Ticks.PER_SECOND);
                    ctx.sounds().play(taker, "clock.fragment");
                    taker.sendActionBar(ctx.message("fragment", Messages.ph("seconds", tuning.fragmentSeconds())));
                    Location at = new Location(ctx.world(), f.position.x(), f.position.y() + 0.8, f.position.z());
                    ctx.fx().critical(Particle.WAX_OFF, at, 10, 0.3, 0.05, null);
                    for (int i = 0; i < 10; i++) {
                        double a = i * Math.PI / 5;
                        int step = i;
                        ctx.tasks().later(i, () -> ctx.fx().cosmetic(Particle.END_ROD,
                                at.clone().add(Math.cos(a) * 0.7, step * 0.12, Math.sin(a) * 0.7), 1, 0, 0, null));
                    }
                    ctx.entities().remove(f.display);
                    it.remove();
                }
            }
        }
        int desired = desiredFragments();
        if (now >= nextFragmentAt && fragments.size() < desired && !spots.isEmpty()) {
            Vec3 spot = freeSpot();
            Location at = new Location(ctx.world(), spot.x(), spot.y() + 0.7, spot.z());
            ItemDisplay display = ctx.entities().item(at, new ItemStack(Material.CLOCK), Transforms.item(0.9f), d -> {
                d.setBrightness(new Display.Brightness(15, 15));
                d.setGlowing(true);
                d.setGlowColorOverride(GOLD);
            });
            fragments.add(new Fragment(spot, display, now + TimeBombClock.fragmentLifetime(now, tuning)));
            nextFragmentAt = now + FragmentBudget.spawnInterval(TimeBombClock.fragmentInterval(now, tuning),
                    fragments.size(), desired);
            ctx.fx().important(Particle.END_ROD, at, 6, 0.25, 0.04, null);
            ctx.sounds().playAt(nearby(at, 16), "clock.fragment-spawn", at);
        }
    }

    /** Target fragment count from the lobby, the clocks, the phase and the spots (see FragmentBudget). */
    int desiredFragments() {
        List<Player> alive = ctx.alive();
        double sum = 0;
        for (Player p : alive) {
            sum += clock.remaining(p.getUniqueId()) / Ticks.PER_SECOND;
        }
        double average = alive.isEmpty() ? 0 : sum / alive.size();
        return FragmentBudget.desired(alive.size(), average, ctx.isOvertime(), spots.size(), tuning.fragmentMaxActive());
    }

    /** A spot without a fragment, preferring the one farthest from the existing fragments. */
    private Vec3 freeSpot() {
        Vec3 best = null;
        double bestScore = -1;
        for (int i = 0; i < 6; i++) {
            Vec3 candidate = spots.get(ctx.random().nextInt(spots.size()));
            double nearest = Double.MAX_VALUE;
            for (Fragment f : fragments) {
                nearest = Math.min(nearest, f.position.horizontalDistanceSquared(candidate));
            }
            if (nearest > bestScore) {
                best = candidate;
                bestScore = nearest;
            }
        }
        return best;
    }

    private List<Player> nearby(Location at, double range) {
        List<Player> out = new ArrayList<>();
        for (Player p : ctx.viewers()) {
            if (p.getWorld().equals(at.getWorld()) && p.getLocation().distanceSquared(at) <= range * range) {
                out.add(p);
            }
        }
        return out;
    }

    private Player nearest(Vec3 position) {
        double r2 = tuning.pickupRadius() * tuning.pickupRadius();
        Player best = null;
        double bestDist = Double.MAX_VALUE;
        for (Player p : ctx.alive()) {
            Location l = p.getLocation();
            double d = position.horizontalDistanceSquared(new Vec3(l.getX(), l.getY(), l.getZ()));
            if (d <= r2 && Math.abs(l.getY() - position.y()) < 2.5 && d < bestDist) {
                best = p;
                bestDist = d;
            }
        }
        return best;
    }

    private void tickHazards(long now) {
        hazards.removeIf(h -> {
            if (now >= h.until()) {
                ctx.entities().remove(h.marker());
                return true;
            }
            return false;
        });
        if (now % 8 == 0) {
            for (Hazard h : hazards) {
                ctx.fx().ring(new Location(ctx.world(), h.center().x(), h.center().y() + 0.2, h.center().z()),
                        tuning.hazardRadius(), 20, Particle.DUST, SessionFx.dust(Color.fromRGB(255, 50, 50), 1.3f), true);
            }
        }
        if (tuning.hazardsAfterSeconds() > 0 && now >= nextHazardAt && !spots.isEmpty()) {
            int count = ctx.isOvertime() ? 2 : 1;
            for (int i = 0; i < count; i++) {
                Vec3 spot = spots.get(ctx.random().nextInt(spots.size()));
                Location at = new Location(ctx.world(), spot.x(), spot.y(), spot.z());
                BlockDisplay marker = ctx.entities().block(at, Material.RED_STAINED_GLASS.createBlockData(),
                        Transforms.flat((float) tuning.hazardRadius(), 0.05f), d -> d.setBrightness(new Display.Brightness(15, 15)));
                hazards.add(new Hazard(spot, now + tuning.hazardDurationTicks(), marker));
            }
            ctx.broadcast(ctx.message("hazard"));
            nextHazardAt = now + tuning.hazardIntervalSeconds() * 20L;
        }
    }

    @Override
    public void onAttack(Player attacker, Player victim) {
        TimeBombClock.StealResult result = clock.steal(attacker.getUniqueId(), victim.getUniqueId(), ctx.gameTicks());
        switch (result) {
            case STOLEN -> {
                ctx.sounds().play(attacker, "clock.steal");
                ctx.sounds().play(victim, "warning");
                attacker.sendActionBar(ctx.message("stole", Messages.ph("seconds", tuning.stealSeconds()),
                        Messages.ph("player", victim.getName())));
                victim.sendActionBar(ctx.message("stolen", Messages.ph("seconds", tuning.stealSeconds()),
                        Messages.ph("player", attacker.getName())));
            }
            case ATTACKER_COOLDOWN, PAIR_COOLDOWN -> attacker.sendActionBar(ctx.message("steal-cooldown"));
            default -> {
                // Nothing to steal or stealing disabled.
            }
        }
    }

    @Override
    public boolean showsOwnOvertimeBanner() {
        return true;
    }

    @Override
    public void onOvertime() {
        overtimeStart = ctx.gameTicks();
        SessionHud.title(ctx.viewers(), ctx.message("overtime-title"), ctx.message("overtime-subtitle"), 4, 40, 10);
        ctx.sounds().play(ctx.viewers(), "clock.collapse");
        if (bigText != null && bigText.isValid()) {
            bigText.text(ctx.message("big-clock-collapse"));
        }
    }

    @Override
    public void onLeave(UUID playerId) {
        clock.remove(playerId);
    }

    @Override
    public void onEliminated(Player player) {
        // a player who fell off kept a running clock on the sidebar until it drained
        clock.remove(player.getUniqueId());
    }

    @Override
    public double tieBreakScore(UUID playerId) {
        return clock.remaining(playerId);
    }

    @Override
    public void eliminationEffect(Player player, Location at) {
        ctx.fx().cosmetic(Particle.SMOKE, at.clone().add(0, 1, 0), 12, 0.3, 0.02, null);
    }

    @Override
    public void victoryEffect(Player winner) {
        Component frozen = Component.text("00:00", NamedTextColor.DARK_RED);
        String winnerTime = Ticks.formatTenths((long) clock.remaining(winner.getUniqueId()));
        for (Player p : ctx.viewers()) {
            if (!p.equals(winner)) {
                p.sendActionBar(frozen);
            }
        }
        winner.sendActionBar(ctx.message("winner-time", Messages.ph("time", winnerTime)));
        if (bigText != null && bigText.isValid()) {
            bigText.text(ctx.message("big-clock-winner", Messages.ph("player", winner.getName()),
                    Messages.ph("time", winnerTime)));
        }
        spinClock(1, 0);
        Effects.confetti(ctx, winner.getLocation().add(0, 1.5, 0));
    }

    @Override
    public Component actionBar(Player player) {
        double left = clock.remaining(player.getUniqueId());
        String key = left > 200 ? "timer-ok" : left > 100 ? "timer-low" : "timer-critical";
        return ctx.message(key, Messages.ph("time", Ticks.formatTenths((long) left)));
    }

    @Override
    public List<Component> sidebar() {
        List<Component> lines = new ArrayList<>();
        List<Map.Entry<UUID, Double>> sorted = new ArrayList<>(clock.all().entrySet());
        sorted.sort(Map.Entry.<UUID, Double>comparingByValue().reversed());
        int shown = 0;
        for (Map.Entry<UUID, Double> e : sorted) {
            if (shown++ >= 6) {
                break;
            }
            Player p = ctx.participant(e.getKey());
            lines.add(ctx.message("sidebar-entry", Messages.ph("player", p == null ? "?" : p.getName()),
                    Messages.ph("time", Ticks.formatTenths(e.getValue().longValue()))));
        }
        return lines;
    }
}
