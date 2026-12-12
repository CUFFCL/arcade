package com.cuffcl.arcade.game.games.beaconblitz;

import com.cuffcl.arcade.animation.Effects;
import com.cuffcl.arcade.animation.Transforms;
import com.cuffcl.arcade.arena.ArenaFeature;
import com.cuffcl.arcade.arena.ArenaPoint;
import com.cuffcl.arcade.arena.ArenaRequirements;
import com.cuffcl.arcade.cinematic.CinematicScript;
import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.fx.SessionFx;
import com.cuffcl.arcade.fx.SoundIds;
import com.cuffcl.arcade.game.ArcadeGame;
import com.cuffcl.arcade.game.GameContext;
import com.cuffcl.arcade.game.GameDefinition;
import com.cuffcl.arcade.util.Ticks;
import com.cuffcl.arcade.util.Vec3;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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

/** BEACON BLITZ: hold the active beacon alone to score; overtime ends on a golden beacon. */
public final class BeaconBlitzGame extends ArcadeGame {

    public static final String ID = "beacon_blitz";
    private static final String BEACONS = "beacons";
    static final Color CYAN = Color.fromRGB(60, 220, 255);
    private static final Color GOLD = Color.fromRGB(255, 200, 40);

    private final BeaconTuning tuning;
    private final BeaconRules rules;
    final List<ArenaPoint> points;
    final double radius;
    private final Map<UUID, Long> knockbackReady = new HashMap<>();
    private int targetScore;
    private int active;
    private long relocateAt;
    private boolean warned;
    private ArenaPoint golden;
    private BlockDisplay beaconBlock;
    private BlockDisplay beam;
    private TextDisplay label;
    private UUID winner;

    public BeaconBlitzGame(GameContext ctx) {
        super(ctx);
        this.tuning = ctx.tuning(BeaconTuning.class);
        this.rules = new BeaconRules(tuning);
        this.points = ctx.arena().points(BEACONS);
        this.radius = ctx.arena().option("capture-radius", tuning.captureRadius());
    }

    public static GameDefinition definition() {
        return GameDefinition.builder(ID)
                .name("Beacon Blitz")
                .color("#3ce0ff")
                .icon(Material.BEACON)
                .tagline("Hold the beacon. Alone.")
                .howToPlay("Stand in the active beacon to score", "Two or more players contest it",
                        "Overtime: hold the golden beacon for 5s")
                .typicalSeconds(210)
                .players(2, 40)
                .overtimeAfter(180)
                .weight(10)
                .arena(ArenaRequirements.builder()
                        .feature(ArenaFeature.points(BEACONS, 3, 16, "Beacon points",
                                "Stand on each capture point and add it (at least 3)."))
                        .feature(ArenaFeature.optionalPoint("golden", "Golden beacon",
                                "Optional: where the overtime golden beacon appears (defaults to a random point)."))
                        .feature(ArenaFeature.number("capture-radius", 2, 10, "Capture radius",
                                "Optional: capture radius in blocks (default 3.5)."))
                        .build())
                .tuning(BeaconTuning::load)
                .factory(BeaconBlitzGame::new)
                .build();
    }

    @Override
    public CinematicScript introCinematic() {
        return BeaconBlitzIntro.script(ctx, this);
    }

    @Override
    public void start() {
        targetScore = BeaconRules.targetScore(ctx.startingCount(), tuning);
        active = ctx.random().nextInt(points.size());
        activate(points.get(active), CYAN);
        scheduleRelocate();
        ctx.broadcast(ctx.message("target", Messages.ph("target", targetScore)));
    }

    private void scheduleRelocate() {
        int span = tuning.relocateMaxSeconds() - tuning.relocateMinSeconds();
        int seconds = tuning.relocateMinSeconds() + (span > 0 ? ctx.random().nextInt(span + 1) : 0);
        relocateAt = ctx.gameTicks() + seconds * 20L;
        warned = false;
    }

    private void activate(ArenaPoint point, Color color) {
        ctx.entities().remove(beaconBlock);
        ctx.entities().remove(beam);
        ctx.entities().remove(label);
        Location at = point.toLocation(ctx.world());
        Material block = color == GOLD ? Material.GOLD_BLOCK : Material.BEACON;
        beaconBlock = ctx.entities().block(at, block.createBlockData(), Transforms.box(1, 1, 1),
                d -> d.setBrightness(new Display.Brightness(15, 15)));
        Material glass = color == GOLD ? Material.YELLOW_STAINED_GLASS : Material.LIGHT_BLUE_STAINED_GLASS;
        beam = ctx.entities().block(at.clone().add(0, 1, 0), glass.createBlockData(), Transforms.box(0.5f, 0.1f, 0.5f), d -> {
            d.setBrightness(new Display.Brightness(15, 15));
            d.setGlowing(true);
            d.setGlowColorOverride(color);
        });
        if (beam != null) {
            BlockDisplay grow = beam;
            ctx.tasks().later(2, () -> Transforms.animate(grow, Transforms.box(0.5f, 30f, 0.5f), 10));
        }
        label = ctx.entities().text(at.clone().add(0, 3.2, 0), ctx.message(color == GOLD ? "golden-label" : "label"),
                d -> d.setTransformation(Transforms.item(1.5f)));
        ctx.sounds().playAt(ctx.viewers(), color == GOLD ? "beacon.golden" : "beacon.activate", at);
        Effects.ring(ctx, at.clone().add(0, 0.2, 0), radius, color, true);
    }

    private ArenaPoint current() {
        return golden != null ? golden : points.get(active);
    }

    private List<UUID> playersInside() {
        Vec3 beacon = current().vec();
        List<UUID> inside = new ArrayList<>();
        for (Player p : ctx.alive()) {
            Location l = p.getLocation();
            if (BeaconRules.inside(new Vec3(l.getX(), l.getY(), l.getZ()), beacon, radius, tuning.captureHeight())) {
                inside.add(p.getUniqueId());
            }
        }
        return inside;
    }

    @Override
    public void tick() {
        long now = ctx.gameTicks();
        Location at = current().toLocation(ctx.world());
        if (now % 10 == 0) {
            ctx.fx().ring(at.clone().add(0, 0.15, 0), radius, 28, Particle.DUST,
                    SessionFx.dust(golden != null ? GOLD : CYAN, 1.2f), true);
        }
        List<UUID> inside = playersInside();
        BeaconRules.Status status = BeaconRules.evaluate(inside);
        if (golden != null) {
            tickGolden(inside, status, at);
            return;
        }
        // the beacon pays every tick, split between everyone inside (exact fractional units)
        List<UUID> scored = rules.awardTick(inside);
        if (now % 20 == 0) {
            for (UUID id : scored) {
                Player p = ctx.participant(id);
                if (p != null) {
                    ctx.sounds().play(p, scored.size() > 1 ? "beacon.point-shared" : "beacon.point",
                            1.0f + (float) Math.min(0.8, rules.score(id) * 0.02));
                    ctx.fx().personal(p, Particle.END_ROD, p.getLocation().add(0, 2.1, 0),
                            scored.size() > 1 ? 1 : 3, 0.15, 0.02, null);
                }
            }
            if (status.control() == BeaconRules.Control.CONTESTED) {
                for (UUID id : inside) {
                    Player p = ctx.participant(id);
                    if (p != null) {
                        ctx.sounds().play(p, "beacon.contested");
                    }
                }
            }
        }
        if (now % 5 == 0) {
            updateLabel(status);
            if (!scored.isEmpty()) {
                // capture energy rising from the beacon to the players who are scoring
                Location top = at.clone().add(0, 1.2, 0);
                for (UUID id : scored) {
                    Player p = ctx.participant(id);
                    if (p != null && ctx.profile(p).optionalVisuals()) {
                        ctx.fx().line(top, p.getLocation().add(0, 1.0, 0), 0.7, Particle.DUST,
                                SessionFx.dust(CYAN, 0.7f), false);
                    }
                }
            }
        }
        UUID leader = rules.leaderAtLeast(targetScore);
        if (leader != null) {
            winner = leader;
        }
        if (!warned && relocateAt - now <= tuning.relocateWarningTicks()) {
            warned = true;
            ctx.broadcast(ctx.message("relocate-warning", Messages.ph("seconds", Math.max(1, (relocateAt - now) / 20))));
        }
        if (now >= relocateAt) {
            active = BeaconRules.nextIndex(active, points.size(), ctx.random());
            ctx.sounds().playAt(ctx.viewers(), "beacon.relocate", at);
            activate(points.get(active), CYAN);
            scheduleRelocate();
            for (Player p : ctx.viewers()) {
                p.sendActionBar(ctx.message("relocated"));
            }
        }
    }

    private void tickGolden(List<UUID> inside, BeaconRules.Status status, Location at) {
        int required = tuning.overtimeCaptureSeconds() * 20;
        UUID captured = rules.tickOvertime(inside, required);
        if (ctx.gameTicks() % 5 == 0) {
            updateLabel(status);
            if (rules.capturer() != null) {
                ctx.sounds().playAt(ctx.viewers(), "beacon.capture", at, 0.8f + 1.2f * rules.captureTicks() / required);
            }
        }
        if (captured != null) {
            winner = captured;
            ctx.sounds().playAt(ctx.viewers(), "beacon.capture-complete", at);
        }
    }

    private void updateLabel(BeaconRules.Status status) {
        if (label == null || !label.isValid()) {
            return;
        }
        Component text = switch (status.control()) {
            case EMPTY -> ctx.message(golden != null ? "golden-label" : "label");
            case CONTESTED -> golden != null || !tuning.contestedScores()
                    ? ctx.message("contested-label", Messages.ph("count", status.inside()))
                    : ctx.message("shared-label", Messages.ph("count", status.inside()),
                    Messages.ph("rate", String.format(Locale.ROOT, "%.2f",
                            rules.ratePerPlayer(status.inside()))));
            case CONTROLLED -> {
                Player owner = ctx.participant(status.owner());
                String name = owner == null ? "?" : owner.getName();
                yield golden != null
                        ? ctx.message("capturing-label", Messages.ph("player", name), Messages.ph("time",
                        Ticks.formatTenths(Math.max(0, tuning.overtimeCaptureSeconds() * 20L - rules.captureTicks()))))
                        : ctx.message("controlled-label", Messages.ph("player", name));
            }
        };
        label.text(text);
    }

    @Override
    public boolean isFinished() {
        return winner != null || lastPlayerStanding();
    }

    @Override
    public List<UUID> timeoutRanking() {
        List<UUID> alive = new ArrayList<>();
        for (Player p : ctx.alive()) {
            alive.add(p.getUniqueId());
        }
        List<UUID> ranked = rules.ranking(alive);
        if (winner != null) {
            ranked.remove(winner);
            ranked.add(0, winner);
        }
        return ranked;
    }

    @Override
    public double tieBreakScore(UUID playerId) {
        return rules.score(playerId);
    }

    @Override
    public void onOvertime() {
        golden = ctx.arena().point("golden");
        if (golden == null) {
            golden = points.get(BeaconRules.nextIndex(active, points.size(), ctx.random()));
        }
        activate(golden, GOLD);
        ctx.broadcast(ctx.message("golden-broadcast", Messages.ph("seconds", tuning.overtimeCaptureSeconds())));
    }

    @Override
    public void onAttack(Player attacker, Player victim) {
        long now = ctx.gameTicks();
        if (now < knockbackReady.getOrDefault(attacker.getUniqueId(), 0L)) {
            return;
        }
        knockbackReady.put(attacker.getUniqueId(), now + tuning.knockbackCooldownTicks());
        Effects.knockback(victim, attacker.getLocation(), tuning.knockback(), 0.3);
        ctx.sounds().playAt(ctx.viewers(), "blast.deflect_ring", victim.getLocation(), 1.4f);
    }

    @Override
    public void victoryEffect(Player winnerPlayer) {
        Location at = winnerPlayer.getLocation();
        Effects.beam(ctx, at, 14, GOLD, false);
        for (int i = 0; i < 3; i++) {
            int ring = i;
            ctx.tasks().later(i * 6L, () -> Effects.ring(ctx, at.clone().add(0, 0.3, 0), 1.5 + ring, GOLD, false));
        }
        Effects.confetti(ctx, at.clone().add(0, 2, 0));
        ctx.sounds().playAt(ctx.viewers(), "beacon.golden", at);
    }

    @Override
    public void eliminationEffect(Player player, Location at) {
        ctx.sounds().playAt(ctx.viewers(), SoundIds.ELIMINATION, at);
    }

    @Override
    public void onFallOut(Player player) {
        // back to their own spawn: this used to drop them right next to the active beacon, which made
        // jumping off the edge the fastest way to it
        ctx.returnToSpawn(player);
        player.sendActionBar(ctx.message("respawned"));
    }

    @Override
    public Component actionBar(Player player) {
        String score = BeaconRules.format(rules.score(player.getUniqueId()));
        if (golden != null) {
            return ctx.message("actionbar-golden", Messages.ph("points", score));
        }
        List<UUID> inside = playersInside();
        boolean in = inside.contains(player.getUniqueId());
        if (in && inside.size() > 1 && tuning.contestedScores()) {
            return ctx.message("actionbar-shared", Messages.ph("points", score), Messages.ph("target", targetScore),
                    Messages.ph("count", inside.size()),
                    Messages.ph("rate", String.format(Locale.ROOT, "%.2f", rules.ratePerPlayer(inside.size()))));
        }
        return ctx.message(in ? "actionbar-inside" : "actionbar", Messages.ph("points", score),
                Messages.ph("target", targetScore));
    }

    @Override
    public List<Component> sidebar() {
        List<Component> lines = new ArrayList<>();
        lines.add(ctx.message("sidebar-target", Messages.ph("target", targetScore)));
        List<UUID> all = new ArrayList<>();
        for (Player p : ctx.alive()) {
            all.add(p.getUniqueId());
        }
        int shown = 0;
        for (UUID id : rules.ranking(all)) {
            if (shown++ >= 5) {
                break;
            }
            Player p = ctx.participant(id);
            lines.add(ctx.message("sidebar-entry", Messages.ph("player", p == null ? "?" : p.getName()),
                    Messages.ph("points", BeaconRules.format(rules.score(id)))));
        }
        return lines;
    }

    BeaconRules rules() {
        return rules;
    }
}
