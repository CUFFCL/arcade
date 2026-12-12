package com.cuffcl.arcade.game.games.simonsays;

import com.cuffcl.arcade.animation.Effects;
import com.cuffcl.arcade.animation.Transforms;
import com.cuffcl.arcade.arena.ArenaFeature;
import com.cuffcl.arcade.arena.ArenaPoint;
import com.cuffcl.arcade.arena.ArenaRequirements;
import com.cuffcl.arcade.cinematic.Actor;
import com.cuffcl.arcade.cinematic.CinematicScript;
import com.cuffcl.arcade.cinematic.IntroKit;
import com.cuffcl.arcade.cinematic.Scene;
import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.fx.SessionFx;
import com.cuffcl.arcade.game.ArcadeGame;
import com.cuffcl.arcade.game.ColorZone;
import com.cuffcl.arcade.game.GameContext;
import com.cuffcl.arcade.game.GameDefinition;
import com.cuffcl.arcade.game.QaRequest;
import com.cuffcl.arcade.game.games.pulsetiles.PulseRules;
import com.cuffcl.arcade.game.games.simonsays.challenge.ArenaQuery;
import com.cuffcl.arcade.game.games.simonsays.challenge.Capability;
import com.cuffcl.arcade.game.games.simonsays.challenge.ChallengeEvaluator;
import com.cuffcl.arcade.game.games.simonsays.challenge.GenContext;
import com.cuffcl.arcade.game.games.simonsays.challenge.InputLog;
import com.cuffcl.arcade.game.games.simonsays.challenge.Requirement;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonAction;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonChallenge;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonChallengeGenerator;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonPhase;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonVoiceLibrary;
import com.cuffcl.arcade.game.games.simonsays.challenge.Step;
import com.cuffcl.arcade.session.SessionHud;
import com.cuffcl.arcade.ui.menu.ItemBuilder;
import com.cuffcl.arcade.util.Cuboid;
import com.cuffcl.arcade.util.MathUtil;
import com.cuffcl.arcade.util.Ticks;
import com.cuffcl.arcade.util.Vec3;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import net.kyori.adventure.title.TitlePart;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/**
 * SIMON SAYS: obey commands that start with "SIMON SAYS", ignore everything else. Commands come
 * from a seeded procedural generator; every command is shown as typed text (never audio only)
 * and optionally voiced with resource-pack clips.
 */
public final class SimonSaysGame extends ArcadeGame implements ArenaQuery {

    public static final String ID = "simon_says";
    /** The intro's two example commands, spoken as shown. */
    private static final List<String> INTRO_REAL = List.of(SimonVoiceLibrary.REAL_PREFIX, SimonVoiceLibrary.phraseToken("JUMP"));
    private static final List<String> INTRO_FAKE = List.of(SimonVoiceLibrary.phraseToken("SNEAK"));
    private static final Color RED = Color.fromRGB(220, 30, 30);
    private static final Color GOLD = Color.fromRGB(255, 200, 40);
    private static final int LIGHTS = 8;

    private enum Phase { TYPING, WINDOW, PAUSE, TRANSITION }

    /** Length of the difficulty-up sequence (darken, Simon, bass hit, title). */
    static final int TRANSITION_TICKS = 70;
    /** How far ahead the next difficulty is announced. */
    static final int NEXT_DIFFICULTY_NOTICE_SECONDS = 12;

    private final SimonTuning tuning;
    private final SimonChallengeGenerator generator;
    private final Map<ColorZone, List<Cuboid>> zones = new EnumMap<>(ColorZone.class);
    private final Map<UUID, InputLog> logs = new HashMap<>();
    private final Map<UUID, Integer> strikes = new HashMap<>();
    private final Map<UUID, Integer> correct = new HashMap<>();
    private final List<BlockDisplay> lights = new ArrayList<>();
    private final Set<Capability> capabilities = EnumSet.of(Capability.SIMON_TARGET, Capability.MARKERS);
    private ItemDisplay simonHead;
    private BlockDisplay markerDisplay;
    private Vec3 marker;
    private Phase phase = Phase.PAUSE;
    private SimonChallenge current;
    private SimonPhase difficulty = SimonPhase.ONE;
    /** How the current command looks (never tells real from fake). */
    private SimonStyle style = SimonStyle.CLASSIC;
    private int styleFrame;
    private long phaseStart;
    private long open;
    private SimonTypewriter typewriter;
    private SimonNarration narration;
    /** Simon's single voice: speech never overlaps. */
    private final SimonVoice speech = new SimonVoice();
    /** Tick the response timer starts (after the reaction buffer). */
    private long timerStart;
    /** Tick the current command's words started to appear (and be spoken): real inputs count from here. */
    private long typedFrom;
    /** Difficulty already announced as coming next. */
    private SimonPhase announcedNext;
    private SimonPhase transitionTo;
    private ColorZone rememberedColor;
    private int rememberedSlot;
    private boolean sneakingContext;
    private boolean sprintingContext;
    private int commandNumber;
    /** Staff visual QA script (null in real matches). */
    private final SimonQa.Script qaScript;
    private int qaIssued;
    private boolean qaDone;

    public SimonSaysGame(GameContext ctx) {
        super(ctx);
        this.tuning = ctx.tuning(SimonTuning.class);
        this.generator = new SimonChallengeGenerator(ctx.seed() ^ 0x51A0_5A15L);
        this.qaScript = ctx.qa() != null && ctx.qa().kind() == QaRequest.Kind.SIMON
                ? SimonQa.script(ctx.qa().simonMode()) : null;
        for (ColorZone c : ColorZone.values()) {
            List<Cuboid> regions = ctx.arena().regions(c.tileKey());
            if (!regions.isEmpty()) {
                zones.put(c, regions);
            }
        }
        if (zones.size() >= 2) {
            capabilities.add(Capability.COLOR_ZONES);
        }
        if (!Double.isNaN(circleRadius())) {
            capabilities.add(Capability.CIRCLE);
        }
    }

    public static GameDefinition definition() {
        ArenaRequirements.Builder req = ArenaRequirements.builder()
                .feature(ArenaFeature.optionalPoint("simon", "Simon position",
                        "Optional: where Simon's head floats (default: above the centre)."))
                .feature(ArenaFeature.number("circle-radius", 2, 30, "Circle radius",
                        "Optional: radius of the circle/ring around the centre (enables circle commands)."));
        ColorZone.tileFeatures(4, "Two or more colours enable colour commands; press NEXT to skip.").forEach(req::feature);
        return GameDefinition.builder(ID)
                .name("Simon Says")
                .color("#d00000")
                .icon(Material.WITHER_SKELETON_SKULL)
                .tagline("Only obey when Simon says so.")
                .howToPlay("Do it only if it starts with SIMON SAYS", "Ignore every other command",
                        "Mistakes give strikes - too many and you're out")
                .typicalSeconds(210)
                .players(2, 60)
                .overtimeAfter(190)
                .weight(15)
                .arena(req.build())
                .tuning(SimonTuning::load)
                .factory(SimonSaysGame::new)
                .build();
    }

    // ------------------------------------------------------------------ ArenaQuery

    @Override
    public ColorZone zoneAt(double x, double y, double z) {
        Vec3 feet = new Vec3(x, y, z);
        for (Map.Entry<ColorZone, List<Cuboid>> e : zones.entrySet()) {
            if (PulseRules.standsOn(feet, e.getValue())) {
                return e.getKey();
            }
        }
        return null;
    }

    @Override
    public Vec3 center() {
        return ctx.arena().center().vec();
    }

    @Override
    public double centerRadius() {
        return tuning.centerRadius();
    }

    @Override
    public double edgeRadius() {
        return ctx.arena().innerRadius() * tuning.edgeFraction();
    }

    @Override
    public double circleRadius() {
        Double r = ctx.arena().options().get("circle-radius");
        return r == null ? Double.NaN : r;
    }

    @Override
    public Vec3 simon() {
        ArenaPoint p = ctx.arena().point("simon");
        return p != null ? p.vec() : center().add(0, tuning.simonHeight(), 0);
    }

    @Override
    public Vec3 marker() {
        return marker;
    }

    @Override
    public double markerRadius() {
        return tuning.markerRadius();
    }

    // ------------------------------------------------------------------ setup & visuals

    private Location simonLocation() {
        Vec3 s = simon();
        return new Location(ctx.world(), s.x(), s.y(), s.z());
    }

    @Override
    public void onArenaReady() {
        Location head = simonLocation();
        simonHead = ctx.entities().item(head, new ItemStack(Material.WITHER_SKELETON_SKULL), Transforms.item(5f),
                d -> d.setBrightness(new Display.Brightness(6, 6)));
        for (int i = 0; i < LIGHTS; i++) {
            double angle = MathUtil.TAU * i / LIGHTS;
            Location at = head.clone().add(Math.cos(angle) * 3.5, -2.5, Math.sin(angle) * 3.5);
            BlockDisplay light = ctx.entities().block(at, Material.RED_STAINED_GLASS.createBlockData(),
                    Transforms.centered(0.6f), d -> {
                        d.setBrightness(new Display.Brightness(15, 15));
                        d.setGlowing(true);
                        d.setGlowColorOverride(RED);
                    });
            if (light != null) {
                lights.add(light);
            }
        }
    }

    private void setLights(Material material, Color glow) {
        for (BlockDisplay light : lights) {
            if (light.isValid()) {
                light.setBlock(material.createBlockData());
                light.setGlowColorOverride(glow);
            }
        }
    }

    private void flashLights() {
        ctx.sounds().playAt(ctx.viewers(), "simon.lights", simonLocation());
        setLights(Material.RED_CONCRETE, RED);
        ctx.tasks().later(10, () -> setLights(Material.RED_STAINED_GLASS, RED));
    }

    private void pulseHead() {
        if (simonHead != null && simonHead.isValid()) {
            Transforms.animate(simonHead, Transforms.item(5.6f), 3);
            ctx.tasks().later(4, () -> Transforms.animate(simonHead, Transforms.item(5f), 4));
        }
    }

    @Override
    public CinematicScript introCinematic() {
        return introScene();
    }

    /**
     * Simon's intro, his theatre in the dark: low ambience, Simon wakes with a bass hit and says
     * "LET THE GAMES BEGIN."; then one real command (SIMON SAYS... JUMP: everyone jumps, green
     * ticks) and one fake (SNEAK, no "Simon says": the one who sneaks gets a red mark and Simon's
     * "WRONG"); then the opening difficulty and the rule.
     */
    /** Shortest time the intro's welcome title is shown, so it can be read (1.7 s). */
    private static final int WELCOME_MIN_TICKS = 34;

    private CinematicScript introScene() {
        Scene scene = new Scene(ctx);
        Vec3 head = simon();
        Vec3 c = scene.at(0, 0, 0);
        Actor[] actors = new Actor[3];
        Vec3[] places = {scene.around(80, 3, 0), scene.around(100, 4.5, 0), scene.around(60, 4.5, 0)};
        int wake = 14;
        int welcome = 20;
        // the title stays readable however long the voice line is
        int welcomeEnd = welcome + Math.max(WELCOME_MIN_TICKS, tuning.voice() ? ctx.sounds().duration("voice.let_the_games_begin") : 0);
        int real = welcomeEnd + 2;
        SimonNarration realPlan = SimonNarration.plan("SIMON SAYS", "JUMP", INTRO_REAL,
                SimonPhase.ONE, tuning, tuning.voice(), id -> ctx.sounds().duration(id));
        int jumpAt = real + realPlan.revealTick() + 4;
        int fake = jumpAt + 38;
        SimonNarration fakePlan = SimonNarration.plan("", "SNEAK", INTRO_FAKE, SimonPhase.ONE, tuning,
                tuning.voice(), id -> ctx.sounds().duration(id));
        int sneakAt = fake + fakePlan.revealTick() + 3;
        int card = sneakAt + 38;

        // the theatre: from the seats up to Simon, then down to the players for the two examples
        scene.camera(0, c.add(0, 1.6, 9), head)
                .camera(welcome, c.add(0, 2.0, 8), head)
                .camera(welcomeEnd, c.add(0.8, 2.4, 7.2), head.add(0, -1.5, 0))
                .camera(fake, c.add(-1.2, 2.2, 7.0), places[0].add(0, 1.4, 0))
                .camera(card, c.add(-0.4, 2.4, 8.0), head)
                .camera(card + 70, c.add(0, 2.6, 8.6), head);
        scene.cue(0, stage -> {
            for (Player p : stage.audience()) {
                p.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, welcome + 16,
                        0, false, false, false));
            }
            setLights(Material.BLACK_STAINED_GLASS, Color.fromRGB(30, 0, 0));
            if (simonHead != null && simonHead.isValid()) {
                simonHead.setBrightness(new Display.Brightness(1, 1));
            }
            ctx.sounds().play(stage.audience(), "simon.ambience");
            for (int i = 0; i < places.length; i++) {
                actors[i] = Actor.spawn(stage, scene.loc(places[i]), Component.text("Player"));
                actors[i].face(scene.loc(head));
            }
        });
        scene.cue(wake, stage -> {
            ctx.sounds().playAt(stage.audience(), "simon.activate", simonLocation());
            if (simonHead != null && simonHead.isValid()) {
                simonHead.setBrightness(new Display.Brightness(15, 15));
                simonHead.setGlowing(true);
                simonHead.setGlowColorOverride(RED);
            }
            setLights(Material.RED_CONCRETE, RED);
            pulseHead();
        });
        scene.cue(welcome, stage -> {
            say(List.of("let_the_games_begin"));
            SessionHud.title(stage.audience(), ctx.message("intro-welcome"), Component.empty(), 6,
                    Math.max(20, welcomeEnd - welcome), 6);
        });
        scene.shownCaption(welcome, "intro-welcome", welcomeEnd - welcome);
        scene.during(welcome, welcomeEnd, 10, (stage, t) -> pulseHead());

        // one real command: SIMON SAYS... JUMP. The explanation goes to the action bar so the
        // command itself stays on screen.
        scene.cue(real, stage -> ctx.sounds().stop(stage.audience(), "simon.ambience"));
        introCommand(scene, real, "SIMON SAYS", "JUMP", INTRO_REAL);
        scene.shownCaption(real, "real command", fake - real);
        scene.cue(jumpAt, stage -> {
            for (Actor a : actors) {
                a.hop(1.2, 10);
            }
        });
        scene.cue(jumpAt + 10, stage -> {
            for (Actor a : actors) {
                IntroKit.correct(ctx, a);
            }
            ctx.sounds().play(stage.audience(), "simon.success");
            for (Player p : stage.audience()) {
                p.sendActionBar(ctx.message("intro-real"));
            }
            say(List.of("good"));
        });
        scene.beat(jumpAt, "real command: everyone jumps");

        // one fake command: SNEAK without "Simon says"
        introCommand(scene, fake, "", "SNEAK", INTRO_FAKE);
        scene.shownCaption(fake, "fake command", card - fake);
        scene.cue(sneakAt, stage -> actors[2].crouch(true));
        scene.cue(sneakAt + 10, stage -> {
            IntroKit.wrong(ctx, actors[2]);
            ctx.sounds().play(stage.audience(), "simon.wrong");
            say(List.of("wrong"));
            IntroKit.correct(ctx, actors[0]);
            IntroKit.correct(ctx, actors[1]);
            for (Player p : stage.audience()) {
                p.sendActionBar(ctx.message("intro-fake"));
            }
            flashLights();
        });
        scene.cue(sneakAt + 26, stage -> actors[2].crouch(false));
        scene.beat(sneakAt, "fake command: the one who sneaks is wrong");

        // the opening difficulty, then the rule
        scene.cue(card, stage -> {
            difficultyLights(SimonPhase.ONE);
            SessionHud.title(stage.audience(), ctx.message("difficulty-title", Messages.comp("difficulty",
                    difficultyName(SimonPhase.ONE))), ctx.message("difficulty-about.1"), 4, 30, 4);
            say(List.of("easy"));
        });
        scene.shownCaption(card, "difficulty", 36);
        scene.cue(card + 34, stage -> {
            for (Actor a : actors) {
                a.remove();
            }
            if (simonHead != null && simonHead.isValid()) {
                simonHead.setGlowing(false);
                simonHead.setBrightness(new Display.Brightness(6, 6));
            }
        });
        return scene.finish(card + 36);
    }

    /** Types one example command in Simon's title, in step with his voice, at scene tick {@code at}. */
    private void introCommand(Scene scene, int at, String prefix, String command,
                              List<String> tokens) {
        SimonNarration plan = SimonNarration.plan(prefix, command, tokens, SimonPhase.ONE, tuning, tuning.voice(),
                id -> ctx.sounds().duration(id));
        SimonTypewriter[] writer = new SimonTypewriter[1];
        scene.cue(at, stage -> {
            writer[0] = SimonTypewriter.timed(prefix, command, plan);
            for (Player p : stage.audience()) {
                p.sendTitlePart(TitlePart.TIMES, Title.Times.times(Duration.ZERO, Duration.ofSeconds(4), Duration.ofMillis(250)));
            }
            voice(plan.prefixTokens());
            pulseHead();
        });
        if (!plan.commandTokens().isEmpty()) {
            scene.cue(at + Math.max(1, plan.commandStart()), stage -> voice(plan.commandTokens()));
        }
        scene.during(at + 1, at + plan.revealTick(), 1, (stage, t) -> {
            if (writer[0] == null) {
                return;
            }
            SimonTypewriter.Frame frame = writer[0].next();
            Component top = frame.title().isEmpty() ? Component.empty() : styledPrefix(frame.title());
            Component bottom = Component.text(frame.subtitle(), NamedTextColor.WHITE).decorate(TextDecoration.BOLD);
            for (Player p : stage.audience()) {
                p.sendTitlePart(TitlePart.TITLE, top);
                p.sendTitlePart(TitlePart.SUBTITLE, bottom);
            }
            if (frame.prefixAdvanced() || (!frame.subtitle().isEmpty() && t % 2 == 0)) {
                ctx.sounds().play(stage.audience(), "simon.type");
            }
        });
    }

    @Override
    public void start() {
        for (Player p : ctx.alive()) {
            logs.put(p.getUniqueId(), new InputLog());
            strikes.put(p.getUniqueId(), 0);
            for (int slot = 0; slot < 9; slot++) {
                p.getInventory().setItem(slot, ItemBuilder.of(Material.LIGHT_GRAY_STAINED_GLASS_PANE, slot + 1)
                        .name(ctx.message("slot-item", Messages.ph("slot", slot + 1))).build());
            }
            p.getInventory().setHeldItemSlot(0);
        }
        phase = Phase.PAUSE;
        phaseStart = ctx.gameTicks() - tuning.pauseTicks() + 20;
        difficultyLights(difficulty);
        broadcastDifficulty(difficulty);
        if (qaScript != null) {
            startQa();
        }
    }

    // ------------------------------------------------------------------ difficulty

    private Component difficultyName(SimonPhase phase) {
        return ctx.message("difficulty." + phase.level());
    }

    private void broadcastDifficulty(SimonPhase phase) {
        ctx.broadcast(ctx.message("difficulty-chat", Messages.comp("difficulty", difficultyName(phase)),
                Messages.comp("about", ctx.message("difficulty-about." + phase.level()))));
    }

    /** Simon's ring of lights takes the colour of the difficulty. */
    private void difficultyLights(SimonPhase phase) {
        setLights(SimonDifficulty.lightMaterial(phase), SimonDifficulty.glow(phase));
    }

    /**
     * Difficulty goes up: the screen darkens, the lights die, Simon swells and says "difficulty
     * increased", a bass hit, the lights return in the new colour with the title, then play goes on.
     */
    private void startTransition(SimonPhase to, long now) {
        phase = Phase.TRANSITION;
        phaseStart = now;
        transitionTo = to;
        setLights(Material.BLACK_STAINED_GLASS, Color.fromRGB(40, 0, 0));
        for (Player p : ctx.viewers()) {
            p.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 50, 0,
                    false, false, false));
        }
        ctx.sounds().playAt(ctx.viewers(), "simon.difficulty-swell", simonLocation());
        if (simonHead != null && simonHead.isValid()) {
            Transforms.animate(simonHead, Transforms.item(6.6f, (float) Math.PI), 14);
        }
        int spoken = tuning.voice() ? Math.max(14, ctx.sounds().duration("voice.difficulty_increased")) : 14;
        ctx.tasks().later(8, () -> say(List.of("difficulty_increased")));
        long hit = 8 + spoken + 2;
        ctx.tasks().later(hit, () -> {
            ctx.sounds().playAt(ctx.viewers(), "simon.difficulty-hit", simonLocation());
            difficultyLights(to);
            flashOnce(to);
            SessionHud.title(ctx.viewers(), ctx.message("difficulty-title", Messages.comp("difficulty", difficultyName(to))),
                    ctx.message("difficulty-about." + to.level()), 2, 40, 10);
            say(List.of(SimonDifficulty.voiceToken(to)));
            if (simonHead != null && simonHead.isValid()) {
                Transforms.animate(simonHead, Transforms.item(5f, 0f), 12);
            }
        });
        broadcastDifficulty(to);
    }

    private void flashOnce(SimonPhase to) {
        Location at = simonLocation();
        ctx.fx().important(Particle.FLASH, at, 1, 0, 0, SimonDifficulty.glow(to));
        Effects.ring(ctx, at.clone().add(0, -2.5, 0), 4.5, SimonDifficulty.glow(to), true);
    }

    private void tickTransition(long now) {
        if (now - phaseStart < TRANSITION_TICKS) {
            return;
        }
        difficulty = transitionTo;
        announcedNext = null;
        phase = Phase.PAUSE;
        phaseStart = now - tuning.pauseTicks() + 10;
    }

    /** Announces the next difficulty once, about twelve seconds before it starts. */
    private void previewNextDifficulty(long now) {
        if (qaScript != null) {
            return;
        }
        SimonPhase upcoming = SimonPhase.forElapsed(now / Ticks.PER_SECOND + NEXT_DIFFICULTY_NOTICE_SECONDS,
                ctx.isOvertime(), tuning.phaseTwoSeconds(), tuning.phaseThreeSeconds(), tuning.phaseFourSeconds());
        if (upcoming.level() > difficulty.level() && upcoming != SimonPhase.FINAL && upcoming != announcedNext) {
            announcedNext = upcoming;
            Component line = ctx.message("next-difficulty", Messages.comp("difficulty", difficultyName(upcoming)));
            ctx.broadcast(line);
            for (Player p : ctx.viewers()) {
                p.sendActionBar(line);
            }
            ctx.sounds().play(ctx.viewers(), "simon.next-difficulty");
        }
    }

    /** QA scripts that are not plain command lists: Final Round and the wrong-answer presentation. */
    private void startQa() {
        if (qaScript.finalRound()) {
            ctx.enterOvertime();
        }
        if (!qaScript.wrongOnly()) {
            return;
        }
        qaDone = true;
        ctx.tasks().later(30, () -> {
            for (Player p : ctx.alive()) {
                SessionHud.title(p, ctx.message("strike-title", Messages.ph("strikes", 1), Messages.ph("max", 2)),
                        ctx.message("strike-real"), 0, 30, 8);
                ctx.sounds().play(p, "strike");
                ctx.sounds().play(p, "voice.wrong");
            }
        });
        ctx.tasks().later(90, () -> {
            flashLights();
            ctx.sounds().play(ctx.viewers(), "simon.fail");
            for (Player p : ctx.alive()) {
                eliminationEffect(p, p.getLocation());
                SessionHud.title(p, ctx.message("strike-title", Messages.ph("strikes", 2), Messages.ph("max", 2)),
                        ctx.message("out.failed"), 0, 40, 10);
            }
        });
        ctx.tasks().later(170, ctx::qaComplete);
    }

    // ------------------------------------------------------------------ flow

    @Override
    public void tick() {
        long now = ctx.gameTicks();
        switch (phase) {
            case PAUSE -> {
                if (qaScript != null && (qaDone || qaIssued >= qaScript.commands())) {
                    if (!qaDone && now - phaseStart >= tuning.pauseTicks()) {
                        qaDone = true;
                        ctx.qaComplete();
                    }
                    return;
                }
                if (difficulty == SimonPhase.FINAL && (now - phaseStart) % 12 == 0) {
                    finalRoomPulse(now);
                }
                if (now - phaseStart >= tuning.pauseTicks() && (ctx.aliveCount() > 1 || ctx.soloPractice())) {
                    nextCommand(now);
                }
            }
            case TYPING -> tickTyping(now);
            case WINDOW -> tickWindow(now);
            case TRANSITION -> tickTransition(now);
            default -> throw new IllegalStateException();
        }
    }

    private int allowedStrikes() {
        return SimonStrikes.allowed(difficulty, tuning);
    }

    private void nextCommand(long now) {
        SimonPhase newPhase = qaScript != null ? qaScript.phaseFor(qaIssued)
                : SimonPhase.forElapsed(now / Ticks.PER_SECOND, ctx.isOvertime(), tuning.phaseTwoSeconds(),
                tuning.phaseThreeSeconds(), tuning.phaseFourSeconds());
        if (newPhase.level() > difficulty.level() && newPhase != SimonPhase.FINAL) {
            // never a silent jump in difficulty: the transition plays first, then the command
            startTransition(newPhase, now);
            return;
        }
        if (newPhase == SimonPhase.FINAL && difficulty != SimonPhase.FINAL) {
            difficultyLights(SimonPhase.FINAL);
        }
        difficulty = newPhase;
        GenContext gen = new GenContext(difficulty, capabilities, new ArrayList<>(zones.keySet()), rememberedColor,
                rememberedSlot, sneakingContext, sprintingContext, tuning.travelTicks(), ctx.aliveCount());
        current = generator.next(gen);
        if (qaScript != null) {
            Predicate<SimonChallenge> wanted =
                    qaScript.filter(qaIssued);
            for (int attempt = 0; attempt < 400 && !wanted.test(current); attempt++) {
                current = generator.next(gen);
            }
            qaIssued++;
        }
        commandNumber++;
        if (usesMarker(current)) {
            placeMarker();
        } else {
            removeMarker();
        }
        narration = SimonNarration.plan(current.prefix(), current.command(), current.voiceTokens(), difficulty, tuning,
                tuning.voice(), id -> ctx.sounds().duration(id));
        typewriter = SimonTypewriter.timed(current.prefix(), current.command(), narration);
        style = SimonStyle.pick(difficulty, ctx.random());
        styleFrame = 0;
        if (ctx.debugLogging()) {
            ctx.debugLog("SIMON COMMAND " + commandNumber + " \"" + current.fullText() + "\" real=" + current.real()
                    + " style=" + style + " typing " + narration.commandStart() + " timerStart " + narration.timerStart());
        }
        // the voice runs with the text: "SIMON SAYS" while the prefix types, the command words while
        // the command types, so the last word is heard as it appears
        voice(narration.prefixTokens());
        if (!narration.commandTokens().isEmpty()) {
            List<String> words = narration.commandTokens();
            ctx.tasks().later(Math.max(1, narration.commandStart()), () -> voice(words));
        }
        if (qaScript != null) {
            for (String line : SimonQa.describe(commandNumber, difficulty, current,
                    narration.timerStart())) {
                ctx.qaDebug(Component.text(line));
            }
        }
        phase = Phase.TYPING;
        phaseStart = now;
        typedFrom = now + Math.max(0, narration.commandStart());
        // a fresh record for this command; it starts while it is typed so reacting to the words as
        // they appear counts (see ChallengeEvaluator#evaluate)
        for (InputLog log : logs.values()) {
            log.clear();
        }
        for (Player p : ctx.viewers()) {
            p.sendTitlePart(TitlePart.TIMES, Title.Times.times(Duration.ZERO, Duration.ofSeconds(10), Duration.ofMillis(250)));
        }
        pulseHead();
    }

    private static boolean usesMarker(SimonChallenge c) {
        return switch (c.requirement()) {
            case Requirement.Single s -> isMarker(s.step());
            case Requirement.All a -> a.steps().stream().anyMatch(SimonSaysGame::isMarker);
            case Requirement.Sequence q -> q.steps().stream().anyMatch(SimonSaysGame::isMarker);
            default -> false;
        };
    }

    private static boolean isMarker(Step step) {
        return step.action() == SimonAction.ENTER_MARKER || step.action() == SimonAction.LEAVE_MARKER;
    }

    private void placeMarker() {
        removeMarker();
        double r = ctx.arena().innerRadius() * 0.55;
        double angle = ctx.random().nextDouble() * MathUtil.TAU;
        double dist = r * (0.4 + 0.6 * ctx.random().nextDouble());
        Location at = ctx.center().add(Math.cos(angle) * dist, 0, Math.sin(angle) * dist);
        marker = new Vec3(at.getX(), at.getY(), at.getZ());
        markerDisplay = ctx.entities().block(at, Material.MAGENTA_STAINED_GLASS.createBlockData(),
                Transforms.flat((float) tuning.markerRadius(), 0.06f), d -> {
                    d.setBrightness(new Display.Brightness(15, 15));
                    d.setGlowing(true);
                    d.setGlowColorOverride(Color.fromRGB(255, 80, 255));
                });
    }

    private void removeMarker() {
        ctx.entities().remove(markerDisplay);
        markerDisplay = null;
        marker = null;
    }

    private Component styledPrefix(String text) {
        return style.prefix(text, styleFrame++);
    }

    private void tickTyping(long now) {
        SimonTypewriter.Frame frame = typewriter.next();
        Component top = frame.title().isEmpty() ? Component.empty() : styledPrefix(frame.title());
        Component bottom = style.command(frame.subtitle());
        for (Player p : ctx.viewers()) {
            p.sendTitlePart(TitlePart.TITLE, top);
            p.sendTitlePart(TitlePart.SUBTITLE, bottom);
        }
        if (frame.prefixAdvanced() || (!frame.subtitle().isEmpty() && now % 2 == 0)) {
            ctx.sounds().play(ctx.viewers(), "simon.type", 0.85f + (frame.title().length() + frame.subtitle().length()) % 5 * 0.05f);
        }
        if (now >= typedFrom && !frame.done()) {
            sampleAll(now);
        }
        if (frame.done()) {
            openWindow(now);
        }
    }

    private void openWindow(long now) {
        phase = Phase.WINDOW;
        // input counts from the moment the command is readable; the timer starts after the buffer
        open = now;
        timerStart = now + narration.bufferTicks();
        sampleAll(now);
        for (Player p : ctx.viewers()) {
            ctx.hud().showBossBar(p);
        }
        ctx.broadcast(ctx.message("command-chat", Messages.comp("text", fullText(current))));
        if (current.real() || !SimonDifficulty.decoysHaveTell(difficulty)) {
            pulseHead();
            setLights(SimonDifficulty.commandMaterial(difficulty), SimonDifficulty.glow(difficulty));
            ctx.tasks().later(6, () -> difficultyLights(difficulty));
        } else {
            // a subtle tell on EASY and NORMAL only: Simon's lights flicker a dim purple for fakes
            setLights(Material.PURPLE_STAINED_GLASS, Color.fromRGB(110, 40, 160));
            ctx.tasks().later(6, () -> difficultyLights(difficulty));
        }
    }

    private Component fullText(SimonChallenge c) {
        Component cmd = style.command(c.command());
        return c.prefix().isEmpty() ? cmd : styledPrefix(c.prefix()).append(Component.space()).append(cmd);
    }

    /** Command speech: starts now (the text is paced to it). */
    private void voice(List<String> tokens) {
        speak(tokens, SimonVoice.Kind.COMMAND);
    }

    /** An announcement: waits until Simon has finished speaking. */
    private void say(List<String> tokens) {
        speak(tokens, SimonVoice.Kind.ANNOUNCE);
    }

    /** Ticks of a monotonic clock (game ticks do not run during the intro). */
    private static long voiceClock() {
        return System.nanoTime() / 50_000_000L;
    }

    /** Plays clips back to back through Simon's single voice channel (see {@link SimonVoice}). */
    private void speak(List<String> tokens, SimonVoice.Kind kind) {
        if (!tuning.voice() || tokens.isEmpty()) {
            return;
        }
        long start = speech.book(voiceClock(), SimonNarration.spoken(tokens, id -> ctx.sounds().duration(id)), kind);
        if (start < 0) {
            return;
        }
        long delay = start;
        for (String token : tokens) {
            String id = "voice." + token;
            ctx.tasks().later(delay, () -> {
                // Simon is the announcer: everyone hears him at full volume wherever they stand (played at
                // his head, a voice faded out towards the arena's edge)
                ctx.sounds().play(ctx.viewers(), id);
                pulseHead();
            });
            delay += Math.max(4, ctx.sounds().duration(id)) + SimonNarration.CLIP_GAP;
        }
    }

    private void sampleAll(long now) {
        for (Player p : ctx.alive()) {
            InputLog log = logs.get(p.getUniqueId());
            if (log == null) {
                continue;
            }
            Location l = p.getLocation();
            log.sample(new InputLog.Sample(now, l.getX(), l.getY(), l.getZ(), l.getYaw(), l.getPitch(), p.isSneaking(),
                    p.isSprinting(), p.getInventory().getHeldItemSlot()));
        }
    }

    private void tickWindow(long now) {
        sampleAll(now);
        long elapsed = now - open;
        int response = current.responseTicks();
        if (now < timerStart) {
            ctx.hud().bossBar(ctx.message("bossbar-ready", Messages.comp("difficulty", difficultyName(difficulty)),
                    Messages.ph("n", commandNumber)), 1f, BossBar.Color.WHITE);
        } else {
            long running = now - timerStart;
            ctx.hud().bossBar(ctx.message("bossbar-run", Messages.ph("time", Ticks.formatTenths(Math.max(0, response - running))),
                    Messages.ph("n", commandNumber), Messages.comp("difficulty", difficultyName(difficulty))),
                    Math.max(0f, 1f - running / (float) response), BossBar.Color.RED);
        }
        cues(elapsed);
        if (marker != null && now % 6 == 0) {
            ctx.fx().ring(new Location(ctx.world(), marker.x(), marker.y() + 0.2, marker.z()), tuning.markerRadius(), 24,
                    Particle.DUST, SessionFx.dust(Color.fromRGB(255, 80, 255), 1.2f), true);
        }
        if (mentionsCircle(current) && now % 8 == 0) {
            ctx.fx().ring(ctx.center().add(0, 0.2, 0), circleRadius(), 40, Particle.DUST,
                    SessionFx.dust(Color.WHITE, 1.2f), true);
        }
        int maxComp = 0;
        for (Player p : ctx.alive()) {
            maxComp = Math.max(maxComp, ctx.compensationTicks(p));
        }
        if (now >= timerStart + response + maxComp) {
            judge();
        }
    }

    private void cues(long elapsed) {
        switch (current.requirement()) {
            case Requirement.SneakUntilBell b -> {
                if (elapsed == b.bellTick()) {
                    ctx.sounds().playAt(ctx.viewers(), "simon.bell", simonLocation());
                    SessionHud.title(ctx.viewers(), Component.empty(), ctx.message("bell"), 0, 15, 5);
                    Effects.ring(ctx, simonLocation().add(0, -2, 0), 4, GOLD, true);
                }
            }
            case Requirement.StillUntilCue c -> {
                if (elapsed == c.cueTick()) {
                    ctx.sounds().play(ctx.viewers(), "simon.success");
                    SessionHud.title(ctx.viewers(), Component.empty(), ctx.message("green-cue"), 0, 15, 5);
                    setLights(Material.LIME_STAINED_GLASS, Color.LIME);
                    ctx.tasks().later(15, () -> setLights(Material.RED_STAINED_GLASS, RED));
                }
            }
            case Requirement.MoveWhileTone t -> {
                boolean playing = elapsed >= t.from() && elapsed <= t.to();
                if (playing && elapsed % 4 == 0) {
                    ctx.sounds().playAt(ctx.viewers(), "simon.gate_tone", simonLocation());
                }
                if (elapsed % 5 == 0) {
                    for (Player p : ctx.alive()) {
                        p.sendActionBar(ctx.message(playing ? "tone-playing" : elapsed > t.to() ? "tone-stopped" : "tone-wait"));
                    }
                }
            }
            default -> {
                // No timed cue for this command.
            }
        }
    }

    private boolean mentionsCircle(SimonChallenge c) {
        if (!capabilities.contains(Capability.CIRCLE)) {
            return false;
        }
        String text = c.command();
        return text.contains("CIRCLE") || text.contains("RING");
    }

    /**
     * SIMON FREEZE PASS / FAIL with what was measured, for every real command with a stillness part
     * (console with debug: true, and QA previews).
     */
    private void logStillness(Player p, InputLog log, long deadline, int grace, ChallengeEvaluator.Outcome outcome) {
        if (!ctx.debugLogging() || !current.real()) {
            return;
        }
        List<Step> steps = switch (current.requirement()) {
            case Requirement.Single single -> List.of(single.step());
            case Requirement.All all -> all.steps();
            default -> List.of();
        };
        if (steps.stream().noneMatch(st -> st.action().kind() == SimonAction.Kind.STILL)) {
            return;
        }
        ChallengeEvaluator.StillCheck check = ChallengeEvaluator.stillCheck(log, open + grace, deadline);
        ctx.debugLog(String.format(Locale.ROOT,
                "SIMON FREEZE %s %s \"%s\" | moved %.2f, allowed %.2f (tolerance %.2f + slide of %.3f b/t), jumps %d,"
                        + " grace %d ticks, ping %d ms, measured ticks %d-%d",
                outcome == ChallengeEvaluator.Outcome.PASS ? "PASS" : "FAIL", p.getName(), current.fullText(),
                check.drift(), check.allowed(), ChallengeEvaluator.STILL_TOLERANCE, check.residualSpeed(), check.jumps(),
                grace, p.getPing(), check.anchorTick() - open, deadline - open));
    }

    private void judge() {
        ctx.hud().bossBar(Component.empty(), 0f, BossBar.Color.RED);
        for (Player p : ctx.viewers()) {
            ctx.hud().hideBossBar(p);
        }
        Map<Player, ChallengeEvaluator.Outcome> results = new HashMap<>();
        for (Player p : ctx.alive()) {
            InputLog log = logs.get(p.getUniqueId());
            if (log == null) {
                continue;
            }
            long deadline = timerStart + current.responseTicks() + ctx.compensationTicks(p);
            int grace = tuning.stillGraceTicks() + ctx.compensationTicks(p);
            ChallengeEvaluator.Outcome outcome = ChallengeEvaluator.evaluate(current, log, typedFrom, open, deadline, grace,
                    this);
            results.put(p, outcome);
            logStillness(p, log, deadline, grace, outcome);
            if (outcome == ChallengeEvaluator.Outcome.FAIL && ctx.debugLogging()) {
                // exactly why, in the console (debug) and, in QA, in chat: no mysterious deaths
                String why = ChallengeEvaluator.explain(current, log, typedFrom, open, deadline, grace, this);
                String detail = String.format(Locale.ROOT, "grace %d ms, ping %d ms", grace * 50, p.getPing());
                ctx.debugLog("SIMON FAIL " + p.getName() + " \"" + current.fullText() + "\" | " + why + " | " + detail);
                ctx.qaDebug(Component.text(p.getName() + ": " + why + " (" + detail + ")", NamedTextColor.RED));
            }
        }
        long failures = results.values().stream().filter(o -> o == ChallengeEvaluator.Outcome.FAIL).count();
        // QA shows every strike; the mercy rule would hide it for a lone tester
        boolean mercy = qaScript == null && SimonStrikes.mercy((int) failures, results.size(), difficulty, tuning);
        if (mercy) {
            ctx.broadcast(ctx.message("mercy"));
        }
        boolean anyEliminated = false;
        long wrongSpoken = -1;
        long eliminatedSpoken = -1;
        for (Map.Entry<Player, ChallengeEvaluator.Outcome> e : results.entrySet()) {
            Player p = e.getKey();
            if (e.getValue() == ChallengeEvaluator.Outcome.PASS || mercy) {
                correct.merge(p.getUniqueId(), 1, Integer::sum);
                p.sendActionBar(ctx.message(current.real() ? "correct" : "correct-decoy"));
                ctx.sounds().play(p, "simon.success");
                continue;
            }
            int count = strikes.merge(p.getUniqueId(), 1, Integer::sum);
            int allowed = allowedStrikes();
            if (SimonStrikes.eliminates(count, difficulty, tuning)) {
                anyEliminated = true;
                ctx.eliminate(p, current.real() ? "failed" : "fooled");
                // the player out hears it from Simon (once per judgement, never over his other lines)
                if (tuning.voice() && eliminatedSpoken < 0) {
                    eliminatedSpoken = speech.book(voiceClock(), ctx.sounds().duration("voice.eliminated"),
                            SimonVoice.Kind.FEEDBACK);
                }
                if (tuning.voice() && eliminatedSpoken >= 0) {
                    long when = eliminatedSpoken;
                    ctx.tasks().later(Math.max(0, when), () -> ctx.sounds().play(p, "voice.eliminated"));
                }
            } else {
                SessionHud.title(p, ctx.message("strike-title", Messages.ph("strikes", count), Messages.ph("max", allowed)),
                        ctx.message(current.real() ? "strike-real" : "strike-decoy"), 0, 30, 8);
                ctx.sounds().play(p, "simon.wrong");
                if (tuning.voice() && wrongSpoken < 0) {
                    wrongSpoken = speech.book(voiceClock(), ctx.sounds().duration("voice.wrong"), SimonVoice.Kind.FEEDBACK);
                }
                if (tuning.voice() && wrongSpoken >= 0) {
                    long when = wrongSpoken;
                    ctx.tasks().later(Math.max(0, when), () -> ctx.sounds().play(p, "voice.wrong"));
                }
            }
        }
        if (anyEliminated) {
            flashLights();
            ctx.sounds().play(ctx.viewers(), "simon.fail");
        }
        updateMemory();
        updateContext(results);
        phase = Phase.PAUSE;
        phaseStart = ctx.gameTicks();
        previewNextDifficulty(phaseStart);
    }

    /** Final round: the room breathes - lights flicker, a low heartbeat, red dust round Simon. */
    private void finalRoomPulse(long now) {
        boolean dark = (now / 12) % 2 == 0;
        setLights(dark ? Material.BLACK_STAINED_GLASS : Material.RED_STAINED_GLASS, RED);
        if (!dark) {
            ctx.sounds().playAt(ctx.viewers(), "simon.final-heartbeat", simonLocation());
            ctx.fx().cosmetic(Particle.DUST, simonLocation().add(0, -1.5, 0), 10, 2.5, 0,
                    SessionFx.dust(RED, 1.6f));
        }
    }

    private void updateMemory() {
        if (current.requirement() instanceof Requirement.Remember) {
            rememberedColor = current.rememberColor();
            rememberedSlot = current.rememberSlot();
            ctx.broadcast(ctx.message("remember-note", Messages.ph("what",
                    rememberedColor != null ? rememberedColor.label() : "SLOT " + rememberedSlot)));
        } else if (current.recallColor() != null) {
            rememberedColor = null;
        } else if (current.recallSlot() > 0) {
            rememberedSlot = 0;
        }
    }

    private void updateContext(Map<Player, ChallengeEvaluator.Outcome> results) {
        int sneaking = 0;
        int sprinting = 0;
        for (Player p : results.keySet()) {
            if (p.isSneaking()) {
                sneaking++;
            }
            if (p.isSprinting()) {
                sprinting++;
            }
        }
        sneakingContext = !results.isEmpty() && sneaking * 2 >= results.size();
        sprintingContext = !results.isEmpty() && sprinting * 2 >= results.size();
    }

    // ------------------------------------------------------------------ input

    private void record(Player player, InputLog.Input input) {
        if (phase != Phase.WINDOW) {
            return;
        }
        InputLog log = logs.get(player.getUniqueId());
        if (log != null) {
            log.record(input, ctx.gameTicks());
        }
    }

    @Override
    public void onJump(Player player) {
        record(player, InputLog.Input.JUMP);
    }

    @Override
    public void onSneak(Player player, boolean sneaking) {
        if (sneaking) {
            record(player, InputLog.Input.SNEAK_PRESS);
        }
    }

    @Override
    public void onSprint(Player player, boolean sprinting) {
        if (sprinting) {
            record(player, InputLog.Input.SPRINT_START);
        }
    }

    @Override
    public void onSwing(Player player) {
        record(player, InputLog.Input.PUNCH);
    }

    @Override
    public void onRightClick(Player player) {
        record(player, InputLog.Input.RIGHT_CLICK);
    }

    @Override
    public void onHotbar(Player player, int previousSlot, int newSlot) {
        record(player, InputLog.Input.SLOT_CHANGE);
    }

    @Override
    public void onLeave(UUID playerId) {
        logs.remove(playerId);
    }

    // ------------------------------------------------------------------ presentation

    @Override
    public boolean showsOwnOvertimeBanner() {
        return true;
    }

    @Override
    public void onOvertime() {
        SessionHud.title(ctx.viewers(), ctx.message("overtime-title"), ctx.message("overtime-subtitle"), 4, 45, 10);
        ctx.sounds().play(ctx.viewers(), "simon.final");
        ctx.sounds().play(ctx.viewers(), "overtime");
        say(List.of("final_round"));
        for (Player p : ctx.viewers()) {
            p.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 40, 0,
                    false, false, false));
        }
        difficultyLights(SimonPhase.FINAL);
        flashOnce(SimonPhase.FINAL);
        broadcastDifficulty(SimonPhase.FINAL);
    }

    @Override
    public double tieBreakScore(UUID playerId) {
        return correct.getOrDefault(playerId, 0) - strikes.getOrDefault(playerId, 0) * 0.5;
    }

    @Override
    public void eliminationEffect(Player player, Location at) {
        ctx.fx().cosmetic(Particle.DUST, at.clone().add(0, 1, 0), 24, 0.35, 0.6, 0.35, 0, SessionFx.dust(RED, 1.3f));
        ctx.fx().critical(Particle.SMOKE, at.clone().add(0, 0.5, 0), 6, 0.2, 0.01, null);
    }

    @Override
    public void victoryEffect(Player winner) {
        say(List.of("you_win"));
        SessionHud.title(winner, ctx.message("you-win-title"), ctx.message("you-win-subtitle"), 4, 50, 10);
        ctx.tasks().later(10, () -> setLights(Material.YELLOW_STAINED_GLASS, GOLD));
        Effects.confetti(ctx, winner.getLocation().add(0, 1.5, 0));
        if (simonHead != null && simonHead.isValid()) {
            simonHead.setGlowing(true);
            simonHead.setGlowColorOverride(GOLD);
        }
    }

    @Override
    public Component actionBar(Player player) {
        if (phase == Phase.WINDOW && current != null && current.requirement() instanceof Requirement.MoveWhileTone) {
            return null;
        }
        // the grade is always on screen; the next grade is added once it has been announced
        Component hud = ctx.message("actionbar-hud", Messages.comp("difficulty", difficultyName(difficulty)),
                Messages.ph("strikes", strikes.getOrDefault(player.getUniqueId(), 0)), Messages.ph("max", allowedStrikes()));
        if (announcedNext != null && announcedNext.level() > difficulty.level()) {
            hud = hud.append(ctx.message("actionbar-next", Messages.comp("difficulty", difficultyName(announcedNext))));
        }
        return hud;
    }

    @Override
    public List<Component> sidebar() {
        return List.of(ctx.message("sidebar-difficulty", Messages.comp("difficulty", difficultyName(difficulty))),
                ctx.message("sidebar-command", Messages.ph("n", commandNumber)),
                ctx.message("sidebar-strikes", Messages.ph("max", allowedStrikes())));
    }

    SimonChallengeGenerator generator() {
        return generator;
    }
}
