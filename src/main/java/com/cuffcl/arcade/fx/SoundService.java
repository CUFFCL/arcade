package com.cuffcl.arcade.fx;

import com.cuffcl.arcade.config.ConfigIssues;
import com.cuffcl.arcade.config.ConfigReader;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiConsumer;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.logging.Logger;
import net.kyori.adventure.key.InvalidKeyException;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.sound.SoundStop;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/**
 * The sound registry. Resolves a logical sound id ({@code "blast.deflect"}) to a custom
 * resource-pack sound or its vanilla fallback, per player, and plays it for individual players only
 * (minigame audio never leaks to players outside a match).
 *
 * <ul>
 *   <li>Custom sounds play for a player only when custom sounds are enabled and that player has
 *       the pack ({@link PackMode}); everyone else hears the vanilla fallback, so gameplay never
 *       depends on the pack.</li>
 *   <li>Priorities: CRITICAL always plays; IMPORTANT is kept on LOW effects; COSMETIC needs NORMAL
 *       or HIGH effects and the player's sounds switched on. Players who turned sounds off hear
 *       CRITICAL cues only.</li>
 *   <li>Positional sounds are only sent to players close enough to hear them.</li>
 *   <li>Lengths of custom sounds come from the pack's index (sound-index.json, bundled in the
 *       jar), so voice lines are paced by the real clips.</li>
 * </ul>
 */
public final class SoundService {

    /** How to decide whether a player has the pack. */
    public enum PackMode {
        /** The client's resource pack status decides (and {@code assume-loaded-when-unknown} when none arrived). */
        AUTO,
        /** Everyone has it (the pack is forced by the server or a proxy that hides the status). */
        ALWAYS,
        /** Never use custom sounds. */
        NEVER
    }

    /** What the bundled pack provides for a cue (QA). */
    public enum Availability { CUSTOM_AVAILABLE, FALLBACK_ONLY, MISSING }

    /** Furthest a positional sound is ever sent, whatever its volume. */
    private static final double MAX_RANGE = 64;

    private static Map<String, Integer> bundledIndex;

    private final Map<String, SoundCue> cues;
    private final Set<String> explicitDuration;
    private final boolean customEnabled;
    private final PackMode mode;
    private final boolean assumeUnknown;
    private final Map<String, Integer> index;
    private final Logger logger;
    private final Set<String> reportedUnknown = new HashSet<>();
    private Predicate<Player> soundsEnabled = p -> true;
    private Predicate<Player> lowEffects = p -> false;
    private BiConsumer<Long, Runnable> scheduler = (delay, task) -> task.run();
    private final SoundMixer mixer = new SoundMixer();
    /** Server ticks for the mixer (wall clock based, so it works before and between matches). */
    private LongSupplier clock = () -> System.nanoTime() / 50_000_000L;

    public SoundService(Map<String, SoundCue> cues, boolean resourcePack, Logger logger) {
        this(cues, Set.of(), true, resourcePack ? PackMode.ALWAYS : PackMode.NEVER, false, bundledIndex(), logger);
    }

    SoundService(Map<String, SoundCue> cues, Set<String> explicitDuration, boolean customEnabled, PackMode mode,
                 boolean assumeUnknown, Map<String, Integer> index, Logger logger) {
        this.cues = Map.copyOf(cues);
        this.explicitDuration = Set.copyOf(explicitDuration);
        this.customEnabled = customEnabled;
        this.mode = mode;
        this.assumeUnknown = assumeUnknown;
        this.index = index == null ? Map.of() : Map.copyOf(index);
        this.logger = logger;
    }

    /**
     * Builds the cue table from the built-in defaults overridden by {@code sounds.yml}. Both formats
     * are read: the current one ({@code sound} = custom key, {@code fallback} = vanilla key) and the
     * earlier one ({@code sound} = vanilla key, {@code pack} = custom key, {@code critical}).
     */
    public static SoundService load(ConfigReader root, Logger logger) {
        return load(root, logger, bundledIndex());
    }

    public static SoundService load(ConfigReader root, Logger logger, Map<String, Integer> index) {
        ConfigReader custom = root.child("custom-sounds");
        boolean legacyPack = root.child("resource-pack").getBoolean("enabled", false);
        boolean enabled = custom.getBoolean("enabled", true);
        PackMode mode = custom.getEnum("detection", PackMode.class, PackMode.AUTO);
        // a server that switched the old resource-pack flag on serves the pack: trust it unless told otherwise
        boolean assume = custom.getBoolean("assume-loaded-when-unknown", legacyPack);
        Map<String, SoundCue> cues = new HashMap<>(SoundIds.defaults());
        Set<String> explicit = new HashSet<>();
        ConfigReader overrides = root.child("sounds");
        for (String id : overrides.raw().getKeys(true)) {
            if (!overrides.raw().isConfigurationSection(id) || !isEntry(overrides.child(id))) {
                continue;
            }
            SoundCue base = cues.get(id);
            ConfigReader entry = overrides.child(id);
            SoundCue cue = parse(entry, base);
            if (cue == null) {
                continue;
            }
            if (entry.has("duration-ticks")) {
                explicit.add(id);
            }
            cues.put(id, cue);
        }
        return new SoundService(cues, explicit, enabled, mode, assume, index, logger);
    }

    private static boolean isEntry(ConfigReader entry) {
        for (String key : List.of("sound", "fallback", "pack", "enabled", "volume", "pitch", "variants", "priority")) {
            if (entry.has(key)) {
                return true;
            }
        }
        return false;
    }

    static SoundCue parse(ConfigReader entry, SoundCue base) {
        boolean modern = entry.has("fallback");
        Key soundKey = entry.has("sound") ? parseKey(entry, "sound", null) : null;
        Key fallback;
        Key pack;
        if (modern) {
            fallback = parseKey(entry, "fallback", base == null ? null : base.fallback());
            pack = soundKey != null ? soundKey : base == null ? null : base.packSound();
        } else if (soundKey != null && soundKey.namespace().equals("arcade")) {
            fallback = base == null ? null : base.fallback();
            pack = soundKey;
        } else {
            fallback = soundKey != null ? soundKey : base == null ? null : base.fallback();
            pack = entry.has("pack") ? parseKey(entry, "pack", null) : base == null ? null : base.packSound();
        }
        if (entry.has("pack") && modern) {
            pack = parseKey(entry, "pack", pack);
        }
        if (fallback == null) {
            entry.warn("fallback", "no vanilla fallback sound; every cue needs one so the game works without the pack");
            return null;
        }
        if ("".equals(entry.getString("sound", "x")) || "none".equalsIgnoreCase(entry.getString("sound", "x"))) {
            pack = null;
        }
        SoundCue.Priority priority = base == null ? SoundCue.Priority.IMPORTANT : base.priority();
        if (entry.has("critical")) {
            priority = entry.getBoolean("critical", false) ? SoundCue.Priority.CRITICAL : SoundCue.Priority.IMPORTANT;
        }
        if (entry.getString("priority", "").equalsIgnoreCase("GAMEPLAY")) {
            priority = SoundCue.Priority.IMPORTANT;
        } else {
            priority = entry.getEnum("priority", SoundCue.Priority.class, priority);
        }
        List<Key> variants = new ArrayList<>();
        for (String raw : entry.getStringList("variants", List.of())) {
            try {
                variants.add(Key.key(raw));
            } catch (InvalidKeyException ex) {
                entry.warn("variants", "'" + raw + "' is not a valid sound key");
            }
        }
        float pitchDefault = base == null ? 1.0f : modern ? base.packPitch() : base.pitch();
        float pitch = (float) entry.getDouble("pitch", pitchDefault, 0.5, 2.0);
        float fallbackPitch = modern ? (float) entry.getDouble("fallback-pitch", base == null ? 1.0 : base.pitch(), 0.5, 2.0)
                : pitch;
        float packPitch = modern ? pitch : base == null ? 1.0f : base.packPitch();
        return new SoundCue(
                fallback,
                (float) entry.getDouble("volume", base == null ? 1.0 : base.volume(), 0.0, 10.0),
                fallbackPitch,
                pack,
                entry.getInt("duration-ticks", base == null ? 10 : base.durationTicks(), 1, 400),
                priority,
                entry.getBoolean("enabled", base == null || base.enabled()),
                entry.getBoolean("positional", base == null || base.positional()),
                variants.isEmpty() && base != null ? base.variants() : variants,
                entry.getInt("delay-ticks", base == null ? 0 : base.delayTicks(), 0, 200),
                packPitch);
    }

    private static Key parseKey(ConfigReader entry, String path, Key def) {
        String raw = entry.getString(path, def == null ? "" : def.asString());
        if (raw.isEmpty() || raw.equalsIgnoreCase("none")) {
            return def;
        }
        try {
            return Key.key(raw);
        } catch (InvalidKeyException ex) {
            entry.warn(path, "'" + raw + "' is not a valid sound key");
            return def;
        }
    }

    public static ConfigIssues validate(ConfigReader root) {
        ConfigIssues issues = new ConfigIssues();
        load(new ConfigReader(root.raw(), root.file(), issues), null);
        return issues;
    }

    /** Lengths (ticks) of the bundled pack's sound events, read once from {@code pack-sound-index.json}. */
    public static synchronized Map<String, Integer> bundledIndex() {
        if (bundledIndex == null) {
            Map<String, Integer> out = new HashMap<>();
            try (InputStream in = SoundService.class.getResourceAsStream("/pack-sound-index.json")) {
                if (in != null) {
                    JsonObject events = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                            .getAsJsonObject().getAsJsonObject("events");
                    for (Map.Entry<String, JsonElement> e : events.entrySet()) {
                        out.put(e.getKey(), e.getValue().getAsJsonObject().get("ticks").getAsInt());
                    }
                }
            } catch (Exception ex) {
                out.clear();
            }
            bundledIndex = Map.copyOf(out);
        }
        return bundledIndex;
    }

    // ------------------------------------------------------------------ settings

    /** Whether custom sounds may be used at all (switch and detection mode). */
    public boolean resourcePackEnabled() {
        return customEnabled && mode != PackMode.NEVER;
    }

    public PackMode packMode() {
        return mode;
    }

    /** Players whose sounds are switched off hear only CRITICAL cues. */
    public void cosmeticFilter(Predicate<Player> filter) {
        this.soundsEnabled = filter == null ? p -> true : filter;
    }

    /** Players on LOW effects do not hear COSMETIC cues. */
    public void lowEffectsFilter(Predicate<Player> filter) {
        this.lowEffects = filter == null ? p -> false : filter;
    }

    /** How delayed cues are scheduled (server scheduler in production, immediate in tests). */
    public void scheduler(BiConsumer<Long, Runnable> value) {
        this.scheduler = value == null ? (delay, task) -> task.run() : value;
    }

    /** Tests: the tick source of the mixer. */
    public void clock(LongSupplier value) {
        this.clock = value;
    }

    /** A player left: forget their mix. */
    public void forget(UUID player) {
        mixer.forget(player);
    }

    /** Whether custom sounds depend on each client's pack answer (detection AUTO). */
    public boolean detectsPack() {
        return customEnabled && mode == PackMode.AUTO;
    }

    /** Whether this player gets custom sounds. */
    public boolean hasPack(Player player) {
        if (!customEnabled || mode == PackMode.NEVER) {
            return false;
        }
        if (mode == PackMode.ALWAYS) {
            return true;
        }
        PackStatus.State state = PackStatus.of(player);
        return state == PackStatus.State.LOADED || state == PackStatus.State.UNKNOWN && assumeUnknown;
    }

    public SoundCue cue(String id) {
        SoundCue cue = cues.get(id);
        if (cue == null && logger != null && reportedUnknown.add(id)) {
            logger.warning("Unknown sound id '" + id + "'");
        }
        return cue;
    }

    public Set<String> ids() {
        return cues.keySet();
    }

    /** What the bundled pack provides for this cue. */
    public Availability availability(String id) {
        SoundCue cue = cues.get(id);
        if (cue == null || cue.packSound() == null) {
            return Availability.FALLBACK_ONLY;
        }
        if (!cue.packSound().namespace().equals("arcade")) {
            return Availability.CUSTOM_AVAILABLE;
        }
        return index.isEmpty() || index.containsKey(cue.packSound().value()) ? Availability.CUSTOM_AVAILABLE
                : Availability.MISSING;
    }

    /**
     * Length of a cue as most players will hear it: the custom clip's real length when custom sounds
     * are in use (an explicit {@code duration-ticks} wins), otherwise the short vanilla fallback.
     */
    public int duration(String id) {
        SoundCue cue = cues.get(id);
        if (cue == null || !cue.enabled()) {
            return 0;
        }
        if (resourcePackEnabled() && cue.packSound() != null && availability(id) != Availability.MISSING) {
            Integer real = index.get(cue.packSound().value());
            return explicitDuration.contains(id) || real == null ? cue.durationTicks() : real;
        }
        return Math.min(cue.durationTicks(), 12);
    }

    // ------------------------------------------------------------------ playing

    /** Resolves what this player hears: a custom sound (or one of its variants) or the fallback. */
    Sound resolve(Player player, SoundCue cue, float pitchMultiplier) {
        boolean custom = cue.packSound() != null && hasPack(player)
                && (index.isEmpty() || !cue.packSound().namespace().equals("arcade")
                || index.containsKey(cue.packSound().value()));
        if (custom) {
            Key key = cue.packSound();
            if (!cue.variants().isEmpty()) {
                int pick = ThreadLocalRandom.current().nextInt(cue.variants().size() + 1);
                key = pick == 0 ? key : cue.variants().get(pick - 1);
            }
            return Sound.sound(key, Sound.Source.MASTER, cue.volume(), clamp(cue.packPitch() * pitchMultiplier));
        }
        return Sound.sound(cue.fallback(), Sound.Source.MASTER, cue.volume(), clamp(cue.pitch() * pitchMultiplier));
    }

    private static float clamp(float pitch) {
        return Math.max(0.5f, Math.min(2.0f, pitch));
    }

    boolean allowed(Player player, SoundCue cue) {
        if (!cue.enabled()) {
            return false;
        }
        return switch (cue.priority()) {
            case CRITICAL -> true;
            case IMPORTANT -> soundsEnabled.test(player);
            case AMBIENT, COSMETIC -> soundsEnabled.test(player) && !lowEffects.test(player)
                    && PerformanceGovernor.current().cosmeticSounds();
        };
    }

    private static boolean inRange(Player player, Location at, SoundCue cue) {
        if (!player.getWorld().equals(at.getWorld())) {
            return false;
        }
        double range = Math.min(MAX_RANGE, 16 * Math.max(1.0, cue.volume()) + 8);
        return player.getLocation().distanceSquared(at) <= range * range;
    }

    private void send(Player player, String id, SoundCue cue, Location at, float pitchMultiplier) {
        if (player == null || !allowed(player, cue)) {
            return;
        }
        boolean positional = at != null && cue.positional();
        if (positional && !inRange(player, at, cue)) {
            return;
        }
        long tick = clock.getAsLong();
        SoundMixer.Verdict verdict = mixer.admit(player.getUniqueId(), id, cue, tick);
        if (verdict == SoundMixer.Verdict.SKIP) {
            return;
        }
        if (verdict == SoundMixer.Verdict.PLAY_AND_DUCK) {
            for (String ambient : mixer.takeAmbient(player.getUniqueId())) {
                stop(List.of(player), ambient);
            }
        }
        if ((tick & 1023) == 0) {
            mixer.prune(tick);
        }
        Sound sound = resolve(player, cue, pitchMultiplier);
        Runnable play = positional ? () -> player.playSound(sound, at.getX(), at.getY(), at.getZ())
                : () -> player.playSound(sound, Sound.Emitter.self());
        if (cue.delayTicks() > 0) {
            scheduler.accept((long) cue.delayTicks(), () -> {
                if (player.isOnline()) {
                    play.run();
                }
            });
        } else {
            play.run();
        }
    }

    /** Plays a sound at the player's own position (only this player hears it). */
    public void play(Player player, String id) {
        play(player, id, 1.0f);
    }

    public void play(Player player, String id, float pitchMultiplier) {
        SoundCue cue = cue(id);
        if (cue != null) {
            send(player, id, cue, null, pitchMultiplier);
        }
    }

    /** Plays a positional sound for one player. */
    public void playAt(Player player, String id, Location at, float pitchMultiplier) {
        SoundCue cue = cue(id);
        if (cue != null) {
            send(player, id, cue, at, pitchMultiplier);
        }
    }

    public void play(Iterable<? extends Player> players, String id) {
        play(players, id, 1.0f);
    }

    public void play(Iterable<? extends Player> players, String id, float pitchMultiplier) {
        SoundCue cue = cue(id);
        if (cue == null) {
            return;
        }
        for (Player player : players) {
            send(player, id, cue, null, pitchMultiplier);
        }
    }

    public void playAt(Iterable<? extends Player> players, String id, Location at) {
        playAt(players, id, at, 1.0f);
    }

    /** A positional sound for the given players; players too far away to hear it are not sent it. */
    public void playAt(Iterable<? extends Player> players, String id, Location at, float pitchMultiplier) {
        SoundCue cue = cue(id);
        if (cue == null) {
            return;
        }
        for (Player player : players) {
            send(player, id, cue, at, pitchMultiplier);
        }
    }

    /** Stops a cue (its custom sound, variants and fallback) for these players, if it is playing. */
    public void stop(Iterable<? extends Player> players, String id) {
        SoundCue cue = cues.get(id);
        if (cue == null) {
            return;
        }
        List<Key> keys = new ArrayList<>(cue.variants());
        keys.add(cue.fallback());
        if (cue.packSound() != null) {
            keys.add(cue.packSound());
        }
        for (Player player : players) {
            for (Key key : keys) {
                player.stopSound(SoundStop.named(key));
            }
        }
    }

    /**
     * QA: plays a cue's custom sound or its fallback for one player regardless of their settings,
     * with optional volume and pitch overrides (null keeps the configured value).
     */
    public Sound preview(Player player, String id, boolean custom, Float volume, Float pitch) {
        SoundCue cue = cues.get(id);
        if (cue == null) {
            return null;
        }
        Key key = custom && cue.packSound() != null ? cue.packSound() : cue.fallback();
        float basePitch = custom && cue.packSound() != null ? cue.packPitch() : cue.pitch();
        Sound sound = Sound.sound(key, Sound.Source.MASTER, volume == null ? Math.max(0.1f, cue.volume()) : volume,
                clamp(pitch == null ? basePitch : pitch));
        player.playSound(sound, Sound.Emitter.self());
        return sound;
    }
}
