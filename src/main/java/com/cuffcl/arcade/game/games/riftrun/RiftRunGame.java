package com.cuffcl.arcade.game.games.riftrun;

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
import com.cuffcl.arcade.game.ColorZone;
import com.cuffcl.arcade.game.GameContext;
import com.cuffcl.arcade.game.GameDefinition;
import com.cuffcl.arcade.session.SessionHud;
import com.cuffcl.arcade.util.Ticks;
import com.cuffcl.arcade.util.Vec3;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Vector;

/** RIFT RUN: reach the right rift before it collapses. */
public final class RiftRunGame extends ArcadeGame {

    public static final String ID = "rift_run";
    private static final String RIFTS = "rifts";
    static final List<ColorZone> PALETTE = List.of(ColorZone.RED, ColorZone.BLUE, ColorZone.GREEN,
            ColorZone.YELLOW, ColorZone.PURPLE, ColorZone.ORANGE);

    /** A rift with its visuals. */
    private record LiveRift(RiftRules.Rift rift, BlockDisplay disc, TextDisplay label) { }

    final RiftTuning tuning;
    final List<Vec3> slots = new ArrayList<>();
    private final List<LiveRift> live = new ArrayList<>();
    private RiftRules.Prompt prompt;
    private int level = 1;
    private int round;
    private long roundStart;
    private int roundTicks;
    private long pauseEnds = -1;

    public RiftRunGame(GameContext ctx) {
        super(ctx);
        this.tuning = ctx.tuning(RiftTuning.class);
        for (ArenaPoint p : ctx.arena().points(RIFTS)) {
            slots.add(p.vec());
        }
    }

    public static GameDefinition definition() {
        return GameDefinition.builder(ID)
                .name("Rift Run")
                .color("#8e2de2")
                .icon(Material.PURPLE_STAINED_GLASS)
                .tagline("Find the right rift. Fast.")
                .howToPlay("Read the prompt: ENTER, AVOID, OR...", "Stand in a safe rift when time runs out",
                        "Rifts start moving later on")
                .typicalSeconds(180)
                .players(2, 50)
                .overtimeAfter(160)
                .weight(10)
                .arena(ArenaRequirements.builder()
                        .feature(ArenaFeature.points(RIFTS, 4, 24, "Rift slots",
                                "Stand on each spot a rift may appear and add it (at least 4, spread them out)."))
                        .build())
                .tuning(RiftTuning::load)
                .factory(RiftRunGame::new)
                .build();
    }

    @Override
    public CinematicScript introCinematic() {
        return RiftRunIntro.script(ctx, this);
    }

    @Override
    public void start() {
        nextRound(ctx.gameTicks());
    }

    private void nextRound(long now) {
        clearRifts();
        round++;
        ctx.roundStarted(round);
        level = RiftRules.level(now / Ticks.PER_SECOND, ctx.isOvertime());
        roundTicks = (int) Math.round(RiftRules.roundTicks(level, RiftRules.spread(slots)) * tuning.timeMultiplier());
        List<ColorZone> colors = new ArrayList<>(PALETTE);
        Collections.shuffle(colors, ctx.random());
        colors = colors.subList(0, RiftRules.colorCount(level, slots.size()));
        prompt = RiftRules.prompt(level, colors, ctx.random());
        for (RiftRules.Rift rift : RiftRules.layout(slots, colors, level, ctx.random())) {
            Vec3 at = rift.from();
            Location loc = new Location(ctx.world(), at.x(), at.y(), at.z());
            Material glass = rift.decoy() ? Material.GRAY_STAINED_GLASS : rift.color().glass();
            BlockDisplay disc = ctx.entities().block(loc, glass.createBlockData(),
                    Transforms.flat((float) tuning.riftRadius(), 0.1f), d -> {
                        d.setTeleportDuration(5);
                        d.setBrightness(new Display.Brightness(15, 15));
                        d.setGlowing(true);
                        d.setGlowColorOverride(rift.decoy() ? Color.GRAY : rift.color().color());
                    });
            Component name = rift.decoy() ? ctx.message("decoy-label") : rift.color().display();
            TextDisplay label = ctx.entities().text(loc.clone().add(0, 2.4, 0), name, d -> {
                d.setTeleportDuration(5);
                d.setTransformation(Transforms.item(1.6f));
            });
            live.add(new LiveRift(rift, disc, label));
        }
        roundStart = now;
        Component text = promptComponent();
        SessionHud.title(ctx.viewers(), text, ctx.message("prompt-sub", Messages.ph("time", Ticks.formatTenths(roundTicks))),
                0, Math.min(40, roundTicks), 6);
        ctx.sounds().play(ctx.viewers(), "rift.prompt");
        ctx.sounds().play(ctx.viewers(), "rift.open");
        ctx.tasks().later(6, () -> ctx.sounds().play(ctx.viewers(), "rift.pulse"));
        if (live.stream().anyMatch(r -> !r.rift().from().equals(r.rift().to()))) {
            ctx.sounds().play(ctx.viewers(), "rift.swap");
            ctx.broadcast(ctx.message("moving"));
        }
        ctx.broadcast(ctx.message("prompt-chat", Messages.comp("prompt", text)));
    }

    private Component promptComponent() {
        Component verb = Component.text(switch (prompt.kind()) {
            case ENTER, ENTER_EITHER -> "ENTER ";
            case AVOID -> "AVOID ";
            case DO_NOT_ENTER -> "DO NOT ENTER ";
        }, NamedTextColor.WHITE).decorate(TextDecoration.BOLD);
        Component out = verb.append(prompt.first().display());
        if (prompt.second() != null) {
            out = out.append(Component.text(" OR ", NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                    .append(prompt.second().display());
        }
        return out;
    }

    private double progress(long now) {
        double moving = Math.max(1, roundTicks - tuning.moveSettleTicks());
        return Math.min(1.0, (now - roundStart) / moving);
    }

    @Override
    public void tick() {
        long now = ctx.gameTicks();
        if (pauseEnds >= 0) {
            if (now >= pauseEnds && !lastPlayerStanding()) {
                pauseEnds = -1;
                nextRound(now);
            }
            return;
        }
        double progress = progress(now);
        if (now % 5 == 0) {
            double ahead = progress(now + 5);
            for (LiveRift r : live) {
                if (!r.rift().from().equals(r.rift().to())) {
                    Vec3 p = r.rift().positionAt(ahead);
                    Location loc = new Location(ctx.world(), p.x(), p.y(), p.z());
                    if (r.disc() != null) {
                        r.disc().teleport(loc);
                    }
                    if (r.label() != null) {
                        r.label().teleport(loc.clone().add(0, 2.4, 0));
                    }
                }
            }
        }
        if (now % 8 == 0) {
            for (LiveRift r : live) {
                Vec3 p = r.rift().positionAt(progress);
                Color color = r.rift().decoy() ? Color.GRAY : r.rift().color().color();
                ctx.fx().ring(new Location(ctx.world(), p.x(), p.y() + 0.2, p.z()), tuning.riftRadius(), 16,
                        Particle.DUST, SessionFx.dust(color, 1.2f), true);
            }
        }
        if (now % 3 == 0) {
            for (LiveRift r : live) {
                if (r.rift().decoy()) {
                    continue;
                }
                Vec3 p = r.rift().positionAt(progress);
                double a = now * 0.35;
                for (int k = 0; k < 2; k++) {
                    double ang = a + k * Math.PI;
                    Location at = new Location(ctx.world(), p.x() + Math.cos(ang) * tuning.riftRadius() * 0.85, p.y() + 0.3,
                            p.z() + Math.sin(ang) * tuning.riftRadius() * 0.85);
                    ctx.fx().cosmetic(Particle.REVERSE_PORTAL, at, 2, 0.05, 0.02, null);
                }
            }
        }
        long left = roundStart + roundTicks - now;
        if (left > 0 && left % 20 == 0) {
            ctx.sounds().play(ctx.viewers(), "countdown.tick", 1.0f + (3 - Math.min(3, left / 20)) * 0.12f);
        }
        if (left <= 0) {
            collapse();
        }
    }

    private void collapse() {
        List<RiftRules.Rift> rifts = new ArrayList<>();
        for (LiveRift r : live) {
            rifts.add(r.rift());
        }
        for (Player p : ctx.alive()) {
            Location l = p.getLocation();
            ColorZone at = RiftRules.colorAt(new Vec3(l.getX(), l.getY(), l.getZ()), rifts, 1.0,
                    tuning.riftRadius() + 0.25);
            if (!prompt.safe(at)) {
                ctx.fx().critical(Particle.PORTAL, l.clone().add(0, 0.5, 0), 40, 0.5, 0.6, null);
                p.setVelocity(new Vector(0, -0.6, 0));
                ctx.eliminate(p, "rifted");
            } else {
                // made it: an entry burst in the rift's colour
                Location burst = l.clone().add(0, 1, 0);
                ctx.fx().personal(p, Particle.REVERSE_PORTAL, burst, 16, 0.3, 0.15, null);
                ctx.fx().cosmetic(Particle.END_ROD, burst, 6, 0.3, 0.05, null);
                ctx.sounds().playAt(List.of(p), "rift.enter", burst);
            }
        }
        ctx.sounds().play(ctx.viewers(), "rift.collapse");
        clearRifts();
        pauseEnds = ctx.gameTicks() + tuning.pauseTicks();
    }

    private void clearRifts() {
        for (LiveRift r : live) {
            ctx.entities().remove(r.disc());
            ctx.entities().remove(r.label());
        }
        live.clear();
    }

    int round() {
        return round;
    }

    /** Where a rift that is safe for this round's prompt is, or null (QA and tests). */
    Vec3 safeRift() {
        for (LiveRift r : live) {
            if (!r.rift().decoy() && prompt.safe(r.rift().color())) {
                return r.rift().to();
            }
        }
        return null;
    }

    @Override
    public boolean showsOwnOvertimeBanner() {
        return true;
    }

    @Override
    public void onOvertime() {
        SessionHud.title(ctx.viewers(), ctx.message("overtime-title"), ctx.message("overtime-subtitle"), 4, 40, 10);
        ctx.sounds().play(ctx.viewers(), SoundIds.OVERTIME);
    }

    @Override
    public void eliminationEffect(Player player, Location at) {
        ctx.fx().cosmetic(Particle.REVERSE_PORTAL, at.clone().add(0, 0.5, 0), 30, 0.4, 0.05, null);
        ctx.sounds().playAt(ctx.viewers(), "rift.collapse", at);
    }

    @Override
    public void victoryEffect(Player winner) {
        Location at = winner.getLocation();
        for (int i = 0; i < PALETTE.size(); i++) {
            ColorZone c = PALETTE.get(i);
            ctx.tasks().later(i * 4L, () -> Effects.ring(ctx, at.clone().add(0, 0.3, 0), 1.5, c.color(), false));
        }
        Effects.confetti(ctx, at.clone().add(0, 2, 0));
    }

    @Override
    public Component actionBar(Player player) {
        if (prompt == null || pauseEnds >= 0) {
            return null;
        }
        List<RiftRules.Rift> rifts = new ArrayList<>();
        for (LiveRift r : live) {
            rifts.add(r.rift());
        }
        Location l = player.getLocation();
        ColorZone at = RiftRules.colorAt(new Vec3(l.getX(), l.getY(), l.getZ()), rifts, progress(ctx.gameTicks()),
                tuning.riftRadius());
        long left = Math.max(0, roundStart + roundTicks - ctx.gameTicks());
        return ctx.message(prompt.safe(at) ? "actionbar-safe" : "actionbar-unsafe",
                Messages.comp("prompt", promptComponent()), Messages.ph("time", Ticks.formatTenths(left)));
    }

    @Override
    public List<Component> sidebar() {
        return List.of(ctx.message("sidebar-round", Messages.ph("round", round)),
                ctx.message("sidebar-level", Messages.ph("level", level)));
    }
}
