package com.cuffcl.arcade.config;

import com.cuffcl.arcade.arena.selection.SelectionRules;
import com.cuffcl.arcade.fx.SoundService;
import com.cuffcl.arcade.game.GameDefinition;
import com.cuffcl.arcade.game.GameRegistry;
import com.cuffcl.arcade.game.LegacyGames;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.logging.Logger;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Loads, validates and hot-swaps the configuration files. Reloading only swaps immutable
 * snapshots; running sessions keep the settings they started with.
 */
public final class ConfigManager {

    public static final List<String> FILES = List.of("config.yml", "games.yml", "rewards.yml", "messages.yml",
            "sounds.yml");

    /** Immutable bundle of every parsed configuration file. */
    public record Snapshot(ArcadeSettings settings, Map<String, GameSettings> games, RewardSettings rewards,
                           Messages messages, SoundService sounds, ConfigIssues issues) {
        public GameSettings game(String id) {
            return games.get(id);
        }
    }

    private final JavaPlugin plugin;
    private final GameRegistry registry;
    private final Logger logger;
    private final Map<String, Double> weightOverrides = new HashMap<>();
    private final Map<String, Boolean> enabledOverrides = new HashMap<>();
    private volatile Snapshot current;

    public ConfigManager(JavaPlugin plugin, GameRegistry registry) {
        this.plugin = plugin;
        this.registry = registry;
        this.logger = plugin.getLogger();
    }

    public Snapshot current() {
        return current;
    }

    /** Writes missing default files. */
    public void saveDefaults() {
        for (String name : FILES) {
            if (!new File(plugin.getDataFolder(), name).exists()) {
                plugin.saveResource(name, false);
            }
        }
    }

    /** Synchronous load used once during enable. */
    public Snapshot loadNow() {
        Snapshot snapshot = parse(readAll());
        install(snapshot);
        return snapshot;
    }

    /** Reads and parses off-thread, then installs the new snapshot on the main thread. */
    public CompletableFuture<Snapshot> reload(Executor io, Executor main) {
        return CompletableFuture.supplyAsync(() -> parse(readAll()), io)
                .thenApplyAsync(snapshot -> {
                    install(snapshot);
                    return snapshot;
                }, main);
    }

    private void install(Snapshot snapshot) {
        current = snapshot;
        for (ConfigIssues.Issue issue : snapshot.issues().all()) {
            logger.warning("Config " + issue);
        }
    }

    private record RawFiles(Map<String, YamlConfiguration> files, Map<String, YamlConfiguration> defaults,
                            ConfigIssues issues) { }

    private RawFiles readAll() {
        ConfigIssues issues = new ConfigIssues();
        Map<String, YamlConfiguration> files = new LinkedHashMap<>();
        Map<String, YamlConfiguration> defaults = new LinkedHashMap<>();
        YamlConfiguration history = bundledHistory();
        for (String name : FILES) {
            YamlConfiguration yaml = new YamlConfiguration();
            File file = new File(plugin.getDataFolder(), name);
            if (file.exists()) {
                try {
                    yaml.load(file);
                } catch (IOException | InvalidConfigurationException ex) {
                    issues.error(name, "", "could not be parsed (" + ex.getMessage().lines().findFirst().orElse("")
                            + "); built-in defaults are used for this file");
                    yaml = new YamlConfiguration();
                }
            }
            for (String note : LegacyGames.adapt(name, yaml)) {
                logger.info(note);
            }
            YamlConfiguration bundled = bundled(name);
            int upgraded = upgradeOldDefaults(name, yaml, bundled, history);
            if (upgraded > 0) {
                logger.info(name + ": " + upgraded + " line(s) still had the default of an earlier version and use the "
                        + "current default now; lines you changed are kept");
            }
            files.put(name, yaml);
            defaults.put(name, bundled);
        }
        return new RawFiles(files, defaults, issues);
    }

    /**
     * The plugin folder holds a full copy of each file as first installed, so without this an
     * unchanged line would keep an earlier version's default forever (old message texts, old
     * tuning). A value equal to one of the earlier bundled defaults recorded in
     * {@code defaults-history.yml} was never customised and is replaced in memory by the current
     * default; any other value is the server's own and is kept.
     */
    static int upgradeOldDefaults(String name, YamlConfiguration file, YamlConfiguration current, YamlConfiguration history) {
        ConfigurationSection earlier = history.getConfigurationSection(name);
        if (earlier == null) {
            return 0;
        }
        int upgraded = 0;
        for (String key : earlier.getKeys(false)) {
            if (!file.contains(key) || !current.contains(key)) {
                continue;
            }
            String value = normalise(file.get(key));
            for (Object old : earlier.getList(key, List.of())) {
                if (normalise(old).equals(value)) {
                    file.set(key, current.get(key));
                    upgraded++;
                    break;
                }
            }
        }
        return upgraded;
    }

    private static String normalise(Object value) {
        return value instanceof List<?> list ? String.join("\n", list.stream().map(String::valueOf).toList())
                : String.valueOf(value);
    }

    /** Keys of the history contain dots, so it is read with another path separator. */
    private YamlConfiguration bundledHistory() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().pathSeparator('/');
        try (InputStream in = plugin.getResource("defaults-history.yml")) {
            if (in != null) {
                yaml.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            }
        } catch (IOException | InvalidConfigurationException ex) {
            logger.severe("Bundled defaults-history.yml is invalid: " + ex.getMessage());
        }
        return yaml;
    }

    private YamlConfiguration bundled(String name) {
        YamlConfiguration yaml = new YamlConfiguration();
        try (InputStream in = plugin.getResource(name)) {
            if (in != null) {
                yaml.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            }
        } catch (IOException | InvalidConfigurationException ex) {
            logger.severe("Bundled default " + name + " is invalid: " + ex.getMessage());
        }
        return yaml;
    }

    private Snapshot parse(RawFiles raw) {
        ConfigIssues issues = raw.issues();
        ArcadeSettings settings = ArcadeSettings.load(new ConfigReader(raw.files().get("config.yml"), "config.yml", issues));
        RewardSettings rewards = RewardSettings.load(new ConfigReader(raw.files().get("rewards.yml"), "rewards.yml", issues));
        Map<String, GameSettings> games = parseGames(new ConfigReader(raw.files().get("games.yml"), "games.yml", issues));
        Messages messages = new Messages(raw.defaults().get("messages.yml"), raw.files().get("messages.yml"),
                settings.branding(), logger);
        SoundService sounds = SoundService.load(new ConfigReader(raw.files().get("sounds.yml"), "sounds.yml", issues), logger);
        return new Snapshot(settings, Map.copyOf(games), rewards, messages, sounds, issues);
    }

    private Map<String, GameSettings> parseGames(ConfigReader root) {
        Map<String, GameSettings> out = new LinkedHashMap<>();
        ConfigReader defaults = root.child("defaults");
        ConfigReader games = root.child("games");
        for (String key : games.keys()) {
            if (registry.find(key).isEmpty() && !LegacyGames.removed(key)) {
                games.warn(key, "unknown game id (known: " + registry.all().stream().map(GameDefinition::id).toList() + ")");
            }
        }
        for (GameDefinition def : registry.all()) {
            ConfigReader g = games.child(def.id());
            boolean enabled = g.getBoolean("enabled", defaults.getBoolean("enabled", true));
            double weight = g.getDouble("weight", def.defaultWeight(), 0, 1000);
            int min = g.getInt("min-players", def.defaultMinPlayers(), 1, 500);
            int max = g.getInt("max-players", Math.max(min, def.defaultMaxPlayers()), 1, 500);
            if (max < min) {
                g.warn("max-players", "is lower than min-players; using min-players");
                max = min;
            }
            int hardCap = g.getInt("hard-cap-seconds", defaults.getInt("hard-cap-seconds", 300, 60, 900), 60, 900);
            int overtime = g.getInt("overtime-after-seconds", def.defaultOvertimeSeconds(), 20, 900);
            if (overtime >= hardCap) {
                g.warn("overtime-after-seconds", "must be lower than hard-cap-seconds; using hard cap - 60");
                overtime = Math.max(20, hardCap - 60);
            }
            Object tuning = def.tuningParser().apply(g.child("tuning"));
            if (weightOverrides.containsKey(def.id())) {
                weight = weightOverrides.get(def.id());
            }
            if (enabledOverrides.containsKey(def.id())) {
                enabled = enabledOverrides.get(def.id());
            }
            out.put(def.id(), new GameSettings(def.id(), enabled, weight, min, max, overtime, hardCap, tuning,
                    selectionOverride(g.child("arena-selection"))));
        }
        return out;
    }

    /** A game's differences from the global arena selection, or null when it has none. */
    private static SelectionRules.SelectionOverride selectionOverride(ConfigReader a) {
        if (a.keys().isEmpty()) {
            return null;
        }
        var d = SelectionRules.defaults();
        var ranges = ArcadeSettings.sizeRanges(a.child("size-ranges"), d.ranges());
        var policy = a.has("missing-size-policy")
                ? a.getEnum("missing-size-policy", SelectionRules.MissingSizePolicy.class, null) : null;
        var strategy = a.has("selection-strategy")
                ? a.getEnum("selection-strategy", SelectionRules.Strategy.class, null) : null;
        return new SelectionRules.SelectionOverride(ranges, policy, strategy);
    }

    /** Runtime override from the public API; survives config reloads until restart. */
    public void overrideWeight(String gameId, double weight) {
        weightOverrides.put(gameId, weight);
        Snapshot s = current;
        GameSettings g = s.games().get(gameId);
        if (g != null) {
            Map<String, GameSettings> copy = new LinkedHashMap<>(s.games());
            copy.put(gameId, g.withWeight(weight));
            current = new Snapshot(s.settings(), Map.copyOf(copy), s.rewards(), s.messages(), s.sounds(), s.issues());
        }
    }

    /** Runtime override from the public API; survives config reloads until restart. */
    public void overrideEnabled(String gameId, boolean enabled) {
        enabledOverrides.put(gameId, enabled);
        Snapshot s = current;
        GameSettings g = s.games().get(gameId);
        if (g != null) {
            Map<String, GameSettings> copy = new LinkedHashMap<>(s.games());
            copy.put(gameId, g.withEnabled(enabled));
            current = new Snapshot(s.settings(), Map.copyOf(copy), s.rewards(), s.messages(), s.sounds(), s.issues());
        }
    }

    /** Re-parses games for a newly registered external game definition. */
    public void refreshGames() {
        Snapshot s = current;
        if (s == null) {
            return;
        }
        Snapshot reparsed = parse(readAll());
        current = new Snapshot(s.settings(), reparsed.games(), s.rewards(), s.messages(), s.sounds(), s.issues());
    }
}
