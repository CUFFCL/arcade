package com.cuffcl.arcade.qa;

import com.cuffcl.arcade.ArcadeCore;
import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.fx.EffectsProfile;
import com.cuffcl.arcade.fx.SoundCue;
import com.cuffcl.arcade.game.GameDefinition;
import com.cuffcl.arcade.game.QaRequest;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonVoiceLibrary;
import com.cuffcl.arcade.scheduler.EventScheduler;
import com.cuffcl.arcade.session.GameSession;
import com.cuffcl.arcade.session.SessionOptions;
import com.cuffcl.arcade.state.GameState;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import java.util.stream.Collectors;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

/**
 * Staff visual QA: plays one moment of a game (intro, elimination, overtime, victory, effects
 * comparison, Simon scripts, solo test game) for the admin, one game after another, with
 * NEXT/REPLAY/REPORT/STOP between previews. Every preview is a test session, so nothing is paid or
 * recorded, and nobody else can join it. After each preview the plugin's temporary entities are
 * counted to prove the cleanup.
 */
public final class QaService {

    /** Elimination cause shown in an elimination preview, per game. */
    static final Map<String, String> CAUSES = Map.ofEntries(
            Map.entry("hot_potato", "exploded"), Map.entry("balley", "blasted"),
            Map.entry("pulse_tiles", "wrong-tile"), Map.entry("hexfall", "fell"),
            Map.entry("beacon_blitz", "fell"), Map.entry("core_collapse", "shockwave"),
            Map.entry("meteor_panic", "crushed"), Map.entry("simon_says", "failed"),
            Map.entry("void_gaze", "gazed"), 
            Map.entry("rift_run", "rifted"), Map.entry("time_bomb", "time-up"));

    private static final int MAX_PREVIEW_TICKS = 20 * 60 * 6;
    /** FULL runs: seconds of normal play before overtime is forced, then seconds of overtime. */
    static final int FULL_PLAY_TICKS = 20 * 60;
    static final int FULL_OVERTIME_TICKS = 20 * 20;

    /** One admin's sequence of previews. */
    static final class Run {
        final UUID admin;
        final QaRequest.Kind kind;
        final List<String> games;
        final String simonMode;
        final EffectsProfile effects;
        final boolean fixedSeed;
        int index;
        GameSession session;
        long runningTicks;
        long totalTicks;
        /** FULL runs: ticks spent in overtime so far. */
        long overtimeTicks;
        String pending;

        Run(UUID admin, QaRequest.Kind kind, List<String> games, String simonMode, EffectsProfile effects,
            boolean fixedSeed) {
            this.admin = admin;
            this.kind = kind;
            this.games = List.copyOf(games);
            this.simonMode = simonMode;
            this.effects = effects;
            this.fixedSeed = fixedSeed;
        }

        String game() {
            return games.get(index);
        }
    }

    private final ArcadeCore core;
    private final EventScheduler scheduler;
    private final Path reportFile;
    private final Map<UUID, Run> runs = new HashMap<>();
    private final Map<UUID, EffectsProfile> viewProfiles = new HashMap<>();
    private BukkitTask task;

    public QaService(ArcadeCore core, EventScheduler scheduler) {
        this.core = core;
        this.scheduler = scheduler;
        this.reportFile = core.plugin().getDataFolder().toPath().resolve("qa-reports.txt");
    }

    public void start() {
        task = Bukkit.getScheduler().runTaskTimer(core.plugin(), this::tick, 1L, 1L);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        for (Run run : runs.values()) {
            if (run.session != null) {
                run.session.qaFinish();
            }
        }
        runs.clear();
    }

    // ------------------------------------------------------------------ runs

    /** Normalises "hotpotato", "hot-potato" and "hot_potato"; "all" means every game in registry order. */
    public List<String> resolveGames(String input) {
        if (input == null || input.equalsIgnoreCase("all")) {
            return core.games().all().stream().map(GameDefinition::id).toList();
        }
        String wanted = input.toLowerCase(Locale.ROOT).replace("-", "").replace("_", "");
        for (GameDefinition d : core.games().all()) {
            if (d.id().replace("_", "").equals(wanted)) {
                return List.of(d.id());
            }
        }
        return List.of();
    }

    /** Effects profile the admin chose for previews in the QA menu, or null for their own setting. */
    public EffectsProfile viewProfile(Player admin) {
        return viewProfiles.get(admin.getUniqueId());
    }

    public void setViewProfile(Player admin, EffectsProfile profile) {
        viewProfiles.put(admin.getUniqueId(), profile);
        admin.sendMessage(core.messages().prefixed("qa.effects-set", Messages.ph("profile", profile.name())));
    }

    /** Starts a preview run. Returns false (with a message) when the admin is busy. */
    public boolean begin(Player admin, QaRequest.Kind kind, List<String> games, String simonMode, EffectsProfile effects,
                         boolean fixedSeed) {
        Messages m = core.messages();
        games = games.stream().flatMap(g -> resolveGames(g).stream()).toList();
        if (games.isEmpty()) {
            admin.sendMessage(m.prefixed("qa.unknown-game"));
            return false;
        }
        GameSession current = core.sessions().sessionOf(admin);
        Run existing = runs.get(admin.getUniqueId());
        if (current != null && (existing == null || existing.session != current)) {
            admin.sendMessage(m.prefixed("qa.busy"));
            return false;
        }
        if (existing != null && existing.session != null) {
            existing.session.qaFinish();
        }
        Run run = new Run(admin.getUniqueId(), kind, games, simonMode,
                effects != null ? effects : viewProfiles.get(admin.getUniqueId()), fixedSeed);
        runs.put(admin.getUniqueId(), run);
        if (existing != null && existing.session != null) {
            run.pending = "launch";
            run.session = existing.session;
            return true;
        }
        launch(admin, run);
        return true;
    }

    private void launch(Player admin, Run run) {
        Messages m = core.messages();
        String gameId = run.game();
        QaRequest request = new QaRequest(run.kind, run.simonMode, run.effects);
        long seed = run.fixedSeed ? (gameId.hashCode() * 7919L) | 1L : 0L;
        EventScheduler.StartResult result = scheduler.startNow(gameId, null,
                SessionOptions.qa(admin.getName(), request, seed));
        if (!result.ok()) {
            admin.sendMessage(m.prefixed(result.errorKey(), Messages.ph("game", gameId)));
            admin.sendMessage(m.prefixed("qa.cannot-start", Messages.ph("game", gameId)));
            navigation(admin, run);
            return;
        }
        GameSession session = result.session();
        GameSession.JoinOutcome joined = session.join(admin);
        if (joined != GameSession.JoinOutcome.JOINED) {
            session.qaFinish();
            admin.sendMessage(m.prefixed("qa.cannot-start", Messages.ph("game", gameId)));
            return;
        }
        run.session = session;
        run.runningTicks = 0;
        run.totalTicks = 0;
        run.overtimeTicks = 0;
        run.pending = null;
        admin.sendMessage(m.prefixed("qa.started", Messages.ph("kind", run.kind.name()),
                Messages.ph("game", session.displayName()), Messages.ph("n", run.index + 1),
                Messages.ph("total", run.games.size()),
                Messages.ph("effects", run.effects == null ? "your setting" : run.effects.name())));
    }

    private void tick() {
        for (Run run : new ArrayList<>(runs.values())) {
            GameSession session = run.session;
            if (session == null) {
                continue;
            }
            Player admin = Bukkit.getPlayer(run.admin);
            run.totalTicks++;
            if (session.state() == GameState.CLOSED) {
                run.session = null;
                closed(admin, run, session);
                continue;
            }
            if (admin == null) {
                session.qaFinish();
                continue;
            }
            if (run.totalTicks > MAX_PREVIEW_TICKS) {
                session.qaFinish();
                continue;
            }
            if (run.pending != null) {
                continue;
            }
            if (session.state().isPlaying()) {
                run.runningTicks++;
                act(admin, run, session, run.runningTicks);
            }
        }
    }

    /** The scripted moment of each preview kind, measured from GO. */
    private void act(Player admin, Run run, GameSession session, long t) {
        String cause = CAUSES.getOrDefault(run.game(), "fell");
        switch (run.kind) {
            case ELIMINATION -> {
                if (t == 20) {
                    session.qaPreviewElimination(admin, cause);
                } else if (t == 110) {
                    session.qaFinish();
                }
            }
            case OVERTIME -> {
                if (t == 20) {
                    session.forceOvertime();
                } else if (t == 160) {
                    session.qaFinish();
                }
            }
            case VICTORY -> {
                if (t == 20) {
                    session.qaVictory(admin);
                }
            }
            case EFFECTS -> {
                if (t == 20) {
                    session.qaPreviewElimination(admin, cause);
                } else if (t == 90) {
                    session.forceOvertime();
                } else if (t == 170) {
                    session.qaVictory(admin);
                }
            }
            case FULL -> {
                // the real game first; then overtime (unless the game already reached it) and the victory
                if (t == FULL_PLAY_TICKS) {
                    session.forceOvertime();
                }
                if (session.state() == GameState.OVERTIME && ++run.overtimeTicks == FULL_OVERTIME_TICKS) {
                    session.qaVictory(admin);
                }
            }
            default -> {
                // CINEMATIC, GAME and SIMON previews are driven by the session itself
            }
        }
    }

    private void closed(Player admin, Run run, GameSession session) {
        int left = countTagged(session.id());
        if (admin == null) {
            runs.remove(run.admin);
            return;
        }
        Messages m = core.messages();
        admin.sendMessage(left == 0
                ? m.prefixed("qa.cleanup-ok", Messages.ph("game", session.displayName()))
                : m.prefixed("qa.cleanup-leftover", Messages.ph("count", left)));
        if ("launch".equals(run.pending)) {
            run.pending = null;
            launch(admin, run);
            return;
        }
        if ("next".equals(run.pending)) {
            run.pending = null;
            run.index++;
            launch(admin, run);
            return;
        }
        if ("replay".equals(run.pending)) {
            run.pending = null;
            launch(admin, run);
            return;
        }
        if ("stop".equals(run.pending)) {
            runs.remove(run.admin);
            admin.sendMessage(m.prefixed("qa.stopped"));
            return;
        }
        navigation(admin, run);
    }

    private void navigation(Player admin, Run run) {
        Messages m = core.messages();
        Component line = m.get("qa.nav-prefix", Messages.ph("game", run.game()), Messages.ph("n", run.index + 1),
                Messages.ph("total", run.games.size()));
        if (run.index + 1 < run.games.size()) {
            line = line.append(Component.space()).append(m.get("qa.button-next")
                    .clickEvent(ClickEvent.runCommand("/minigame qa next")));
        }
        line = line.append(Component.space())
                .append(m.get("qa.button-replay").clickEvent(ClickEvent.runCommand("/minigame qa replay")))
                .append(Component.space())
                .append(m.get("qa.button-report").clickEvent(ClickEvent.suggestCommand("/minigame qa report ")))
                .append(Component.space())
                .append(m.get("qa.button-stop").clickEvent(ClickEvent.runCommand("/minigame qa stop")));
        admin.sendMessage(line);
    }

    public void next(Player admin) {
        control(admin, "next");
    }

    public void replay(Player admin) {
        control(admin, "replay");
    }

    public void stop(Player admin) {
        control(admin, "stop");
    }

    private void control(Player admin, String action) {
        Run run = runs.get(admin.getUniqueId());
        if (run == null) {
            admin.sendMessage(core.messages().prefixed("qa.no-run"));
            return;
        }
        if ("next".equals(action) && run.index + 1 >= run.games.size()) {
            admin.sendMessage(core.messages().prefixed("qa.run-complete"));
            return;
        }
        if (run.session != null) {
            run.pending = action;
            run.session.qaFinish();
            return;
        }
        switch (action) {
            case "next" -> {
                run.index++;
                launch(admin, run);
            }
            case "replay" -> launch(admin, run);
            default -> {
                runs.remove(run.admin);
                admin.sendMessage(core.messages().prefixed("qa.stopped"));
            }
        }
    }

    /** Whether the admin has a QA run (preview or navigation pending). */
    public boolean hasRun(Player admin) {
        return runs.containsKey(admin.getUniqueId());
    }

    // ------------------------------------------------------------------ reports

    public void report(Player admin, String text) {
        Run run = runs.get(admin.getUniqueId());
        Location l = admin.getLocation();
        String line = Instant.now() + " | " + admin.getName() + " | " + (run == null ? "-" : run.kind + " " + run.game())
                + " | " + l.getWorld().getName() + " " + l.getBlockX() + " " + l.getBlockY() + " " + l.getBlockZ()
                + " | " + text.replace('\n', ' ') + System.lineSeparator();
        Bukkit.getScheduler().runTaskAsynchronously(core.plugin(), () -> {
            try {
                Files.createDirectories(reportFile.getParent());
                Files.writeString(reportFile, line, StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                        StandardOpenOption.APPEND);
            } catch (IOException ex) {
                core.logger().log(Level.WARNING, "Could not write the QA report", ex);
            }
        });
        admin.sendMessage(core.messages().prefixed("qa.reported", Messages.ph("file", "plugins/Arcade/qa-reports.txt")));
    }

    // ------------------------------------------------------------------ sounds

    /** Last sound previewed per admin, for REPLAY. */
    private final Map<UUID, String[]> lastSound = new HashMap<>();

    /** Plays a sound id, a resource pack key or any namespaced key, and says exactly what was played. */
    public void playSound(Player admin, String input, boolean forceFallback, boolean forcePack) {
        playSound(admin, input, forceFallback, forcePack, null, null);
    }

    /**
     * Plays a cue as the custom sound (when it has one and the fallback was not asked for) or as its
     * vanilla fallback, with optional volume and pitch overrides, and reports what was played and
     * whether the bundled pack provides it.
     */
    public void playSound(Player admin, String input, boolean forceFallback, boolean forcePack, Float volume, Float pitch) {
        Messages m = core.messages();
        Optional<String> id = findSoundId(input);
        if (id.isEmpty()) {
            int colon = input.indexOf(':');
            if (colon <= 0 || colon == input.length() - 1 || !Key.parseable(input)) {
                admin.sendMessage(m.prefixed("qa.sound-unknown", Messages.ph("soundkey", input)));
                return;
            }
            admin.playSound(Sound.sound(Key.key(input), Sound.Source.MASTER, volume == null ? 1f : volume,
                    pitch == null ? 1f : pitch), Sound.Emitter.self());
            admin.sendMessage(m.prefixed("qa.sound-raw", Messages.ph("soundkey", input)));
            return;
        }
        SoundCue cue = core.sounds().cue(id.get());
        boolean custom = cue.packSound() != null && !forceFallback
                && (forcePack || core.sounds().hasPack(admin));
        Sound played = core.sounds().preview(admin, id.get(), custom, volume, pitch);
        lastSound.put(admin.getUniqueId(), new String[] {id.get(), custom ? "custom" : "fallback",
                volume == null ? "" : volume.toString(), pitch == null ? "" : pitch.toString()});
        String status = status(id.get());
        String reason = cue.packSound() == null ? "no custom sound" : !core.sounds().resourcePackEnabled()
                ? "custom sounds are off in sounds.yml" : forceFallback ? "fallback requested" : "you do not have the pack";
        Component line = m.prefixed(custom ? "qa.sound-pack" : "qa.sound-fallback", Messages.ph("id", id.get()),
                Messages.ph("soundkey", played.name().asString()), Messages.ph("ticks", core.sounds().duration(id.get())),
                Messages.ph("reason", reason), Messages.ph("status", status),
                Messages.ph("volume", String.format(Locale.ROOT, "%.2f", played.volume())),
                Messages.ph("pitch", String.format(Locale.ROOT, "%.2f", played.pitch())));
        if (custom) {
            line = line.append(Component.space()).append(m.get("qa.button-play-fallback")
                    .clickEvent(ClickEvent.runCommand("/minigame qa sound " + id.get() + " fallback")));
        } else if (cue.packSound() != null) {
            line = line.append(Component.space()).append(m.get("qa.button-play-pack")
                    .clickEvent(ClickEvent.runCommand("/minigame qa sound " + id.get() + " custom")));
        }
        admin.sendMessage(line);
    }

    /** Pack keys of earlier versions (arcade:simon.jump, arcade:arcade.go...) mapped to the current ones. */
    static String modernKey(String key) {
        if (!key.startsWith("arcade:")) {
            return key;
        }
        String event = key.substring("arcade:".length());
        if (event.equals("arcade.stinger")) {
            return "arcade:global.cinematic_start";
        }
        for (String[] map : new String[][] {{"arcade.", "global."}, {"simon.", "simon_says."}, {"potato.", "hot_potato."},
                {"core.", "core_collapse."}}) {
            if (event.startsWith(map[0])) {
                event = map[1] + event.substring(map[0].length());
                break;
            }
        }
        // Simon's lines moved from simon_says/ to simon_voice/; his old single words (jump, then,
        // simon_says) are now whole lines (cmd_jump, word_then, prefix_simon_says)
        String line = event.startsWith("simon_says.") ? event.substring("simon_says.".length()) : null;
        if (line != null) {
            for (String candidate : new String[] {line, "cmd_" + line, "word_" + line, "prefix_" + line}) {
                if (SimonVoiceLibrary.has(candidate)) {
                    return "arcade:simon_voice." + candidate;
                }
            }
        }
        return "arcade:" + event;
    }

    /** CUSTOM AVAILABLE, FALLBACK ONLY or MISSING (custom key set but not in the bundled pack). */
    public String status(String id) {
        return switch (core.sounds().availability(id)) {
            case CUSTOM_AVAILABLE -> "CUSTOM AVAILABLE";
            case FALLBACK_ONLY -> "FALLBACK ONLY";
            case MISSING -> "MISSING";
        };
    }

    /** Plays the admin's last previewed sound again, the same way. */
    public void replaySound(Player admin) {
        String[] last = lastSound.get(admin.getUniqueId());
        if (last == null) {
            admin.sendMessage(core.messages().prefixed("qa.sound-nothing"));
            return;
        }
        playSound(admin, last[0], last[1].equals("fallback"), last[1].equals("custom"),
                last[2].isEmpty() ? null : Float.parseFloat(last[2]), last[3].isEmpty() ? null : Float.parseFloat(last[3]));
    }

    /** Plays a cue three times: quiet, configured, loud (or low, configured, high pitch). */
    public void sweepSound(Player admin, String id, boolean custom, boolean volume) {
        SoundCue cue = core.sounds().cue(id);
        if (cue == null) {
            return;
        }
        float[] steps = volume ? new float[] {0.4f, 1.0f, 1.6f} : new float[] {0.8f, 1.0f, 1.2f};
        for (int i = 0; i < steps.length; i++) {
            float step = steps[i];
            core.plugin().getServer().getScheduler().runTaskLater(core.plugin(), () -> {
                if (admin.isOnline()) {
                    float base = custom ? cue.packPitch() : cue.pitch();
                    playSound(admin, id, !custom, custom, volume ? Math.max(0.05f, cue.volume() * step) : null,
                            volume ? null : base * step);
                }
            }, i * 18L);
        }
    }

    Optional<String> findSoundId(String input) {
        Set<String> ids = core.sounds().ids();
        if (ids.contains(input)) {
            return Optional.of(input);
        }
        input = modernKey(input);
        for (String id : ids) {
            SoundCue cue = core.sounds().cue(id);
            if (cue.packSound() != null && cue.packSound().asString().equalsIgnoreCase(input)) {
                return Optional.of(id);
            }
        }
        return Optional.empty();
    }

    /** Sound category shown in the sound tester: global, or the game the sound belongs to. */
    public static String category(String id) {
        String prefix = id.contains(".") ? id.substring(0, id.indexOf('.')) : id;
        return switch (prefix) {
            case "potato" -> "HOT POTATO";
            case "blast" -> "BALLEY";
            case "pulse" -> "PULSE TILES";
            case "hex" -> "HEXFALL";
            case "beacon" -> "BEACON BLITZ";
            case "core" -> "CORE COLLAPSE";
            case "meteor" -> "METEOR PANIC";
            case "simon", "voice" -> "SIMON SAYS";
            case "gaze" -> "VOID GAZE";
            case "rift" -> "RIFT RUN";
            case "clock" -> "TIME BOMB";
            default -> "GLOBAL";
        };
    }

    public static final List<String> CATEGORIES = List.of("GLOBAL", "HOT POTATO", "BALLEY", "PULSE TILES", "HEXFALL",
            "BEACON BLITZ", "CORE COLLAPSE", "METEOR PANIC", "SIMON SAYS", "VOID GAZE", "RIFT RUN",
            "TIME BOMB");

    public List<String> soundsIn(String category) {
        return core.sounds().ids().stream().filter(id -> category(id).equals(category)).sorted()
                .collect(Collectors.toList());
    }

    // ------------------------------------------------------------------ entities

    /** One plugin-owned temporary entity. */
    public record TaggedEntity(Entity entity, String sessionId, String game, boolean orphan) { }

    public List<TaggedEntity> taggedEntities() {
        Map<String, String> active = new HashMap<>();
        for (GameSession s : core.sessions().all()) {
            active.put(s.id(), s.definition().id());
        }
        List<TaggedEntity> out = new ArrayList<>();
        for (World world : Bukkit.getWorlds()) {
            for (Entity e : world.getEntities()) {
                String owner = e.getPersistentDataContainer().get(core.entityTag(), PersistentDataType.STRING);
                if (owner != null) {
                    String game = active.get(owner);
                    out.add(new TaggedEntity(e, owner, game == null ? "-" : game, game == null));
                }
            }
        }
        return out;
    }

    int countTagged(String sessionId) {
        int n = 0;
        for (TaggedEntity t : taggedEntities()) {
            if (t.sessionId().equals(sessionId)) {
                n++;
            }
        }
        return n;
    }

    /** Removes plugin-tagged entities whose session no longer exists. Never touches untagged entities. */
    public int cleanupOrphans() {
        int removed = 0;
        for (TaggedEntity t : taggedEntities()) {
            if (t.orphan()) {
                t.entity().remove();
                removed++;
            }
        }
        return removed;
    }

    public void listEntities(Player admin) {
        Messages m = core.messages();
        List<TaggedEntity> all = taggedEntities();
        admin.sendMessage(m.get("qa.entities-header", Messages.ph("count", all.size()),
                Messages.ph("orphans", all.stream().filter(TaggedEntity::orphan).count())));
        int shown = 0;
        for (TaggedEntity t : all) {
            if (shown++ >= 30) {
                admin.sendMessage(m.get("qa.entities-more", Messages.ph("count", all.size() - 30)));
                break;
            }
            Entity e = t.entity();
            long viewers = Bukkit.getOnlinePlayers().stream().filter(p -> p.getWorld().equals(e.getWorld()) && p.canSee(e))
                    .count();
            Location l = e.getLocation();
            admin.sendMessage(m.get(t.orphan() ? "qa.entity-orphan" : "qa.entity-line",
                    Messages.ph("type", e.getType().name().toLowerCase(Locale.ROOT)),
                    Messages.ph("session", t.sessionId().substring(0, Math.min(8, t.sessionId().length()))),
                    Messages.ph("game", t.game()), Messages.ph("age", e.getTicksLived() / 20),
                    Messages.ph("pos", l.getWorld().getName() + " " + l.getBlockX() + " " + l.getBlockY() + " " + l.getBlockZ()),
                    Messages.ph("viewers", viewers)));
        }
    }
}
