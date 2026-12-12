package com.cuffcl.arcade.arena;

import com.cuffcl.arcade.arena.selection.ArenaSelector;
import com.cuffcl.arcade.arena.selection.SelectionRules;
import com.cuffcl.arcade.arena.setup.SetupService;
import com.cuffcl.arcade.config.GameSettings;
import com.cuffcl.arcade.game.GameDefinition;
import com.cuffcl.arcade.game.GameRegistry;
import com.cuffcl.arcade.game.LegacyGames;
import com.cuffcl.arcade.util.Cuboid;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Function;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

/** Stores arenas in {@code arenas.yml}, validates them, chooses among them and hands out exclusive locks. */
public final class ArenaManager {

    private final File file;
    private final Executor io;
    private final Logger logger;
    private final GameRegistry games;
    private final Map<String, Arena> arenas = new LinkedHashMap<>();
    private final Set<String> inUse = new HashSet<>();
    private final Map<String, Deque<String>> recent = new HashMap<>();
    private final Map<String, String> forcedNext = new HashMap<>();
    private Function<String, SelectionRules> rulesFor = game -> SelectionRules.defaults();
    private Function<String, GameSettings> settingsFor = game -> null;

    /** A resolved player range of an arena. */
    public record Capacity(int min, int max) {
        public boolean holds(int players) {
            return players <= max;
        }
    }

    /** Result of choosing an arena for a player count. */
    public record Decision(Optional<Arena> arena, ArenaSelector.Fit fit, ArenaSize preferredSize, Map<String, String> rejected) { }

    public ArenaManager(File file, Executor io, Logger logger, GameRegistry games) {
        this.file = file;
        this.io = io;
        this.logger = logger;
        this.games = games;
    }

    /** Where the selection rules and game settings of the current configuration come from. */
    public void bindConfig(Function<String, SelectionRules> rules, Function<String, GameSettings> settings) {
        this.rulesFor = rules;
        this.settingsFor = settings;
    }

    /** Loads arenas during startup. Invalid entries are reported and skipped. */
    public void loadNow() {
        arenas.clear();
        if (!file.exists()) {
            return;
        }
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file);
        } catch (IOException | InvalidConfigurationException ex) {
            logger.severe("arenas.yml could not be parsed, no arenas loaded: " + ex.getMessage());
            return;
        }
        ConfigurationSection root = yaml.getConfigurationSection("arenas");
        if (root == null) {
            return;
        }
        for (String id : root.getKeys(false)) {
            try {
                Arena arena = parse(id, root.getConfigurationSection(id));
                arenas.put(arena.id(), arena);
            } catch (RuntimeException ex) {
                logger.severe("Arena '" + id + "' in arenas.yml is invalid and was skipped: " + ex.getMessage());
            }
        }
        logger.info("Loaded " + arenas.size() + " arena(s)");
        long retired = arenas.values().stream().filter(a -> LegacyGames.removed(a.gameId())).count();
        if (retired > 0) {
            logger.info(retired + " arena(s) belong to a game that was removed (" + String.join(", ",
                    LegacyGames.REMOVED) + "); they stay in arenas.yml and are never chosen");
        }
        migrateOldFormat(root);
    }

    /**
     * Arenas saved before the size system have no setup version. They load as size ANY: every player
     * count their game allows, exactly as before. The file is rewritten once with the new fields added,
     * after a copy of the old file is kept next to it. Nothing else about the arena changes.
     */
    private void migrateOldFormat(ConfigurationSection root) {
        List<String> old = new ArrayList<>();
        for (String id : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(id);
            if (s != null && !s.contains("setup-version")) {
                old.add(id);
            }
        }
        if (old.isEmpty()) {
            return;
        }
        if (arenas.size() != root.getKeys(false).size()) {
            logger.warning("arenas.yml has entries that could not be read, so it was not rewritten; "
                    + old.size() + " arena(s) stay in the old format until they are fixed");
            return;
        }
        File backup = new File(file.getPath() + ".pre-size-system.bak");
        try {
            if (!backup.exists()) {
                Files.copy(file.toPath(), backup.toPath());
            }
            Files.writeString(file.toPath(), serialize(arenas.values()), StandardCharsets.UTF_8);
            logger.info("Migrated " + old.size() + " arena(s) to the size system as size ANY (no size or capacity of their own; "
                    + "they keep working as before). Old file: " + backup.getName());
        } catch (IOException ex) {
            logger.severe("Could not migrate arenas.yml, it stays as it is: " + ex.getMessage());
        }
    }

    static Arena parse(String id, ConfigurationSection s) {
        if (s == null) {
            throw new IllegalArgumentException("not a section");
        }
        if (!SetupService.validId(id)) {
            // ids name files (restore journals), so anything but the setup alphabet is refused
            throw new IllegalArgumentException("arena ids use 2-32 characters: a-z, 0-9, _ and -");
        }
        String game = GameRegistry.normalize(require(s, "game"));
        Map<String, List<ArenaPoint>> points = new LinkedHashMap<>();
        ConfigurationSection pointSection = s.getConfigurationSection("points");
        if (pointSection != null) {
            for (String key : pointSection.getKeys(false)) {
                List<ArenaPoint> list = new ArrayList<>();
                for (String raw : pointSection.getStringList(key)) {
                    list.add(ArenaPoint.parse(raw));
                }
                points.put(key, list);
            }
        }
        Map<String, List<Cuboid>> regions = new LinkedHashMap<>();
        ConfigurationSection regionSection = s.getConfigurationSection("regions");
        if (regionSection != null) {
            for (String key : regionSection.getKeys(false)) {
                List<Cuboid> list = new ArrayList<>();
                for (String raw : regionSection.getStringList(key)) {
                    list.add(parseCuboid(raw));
                }
                regions.put(key, list);
            }
        }
        Map<String, Double> options = new LinkedHashMap<>();
        ConfigurationSection optionSection = s.getConfigurationSection("options");
        if (optionSection != null) {
            for (String key : optionSection.getKeys(false)) {
                options.put(key, optionSection.getDouble(key));
            }
        }
        return new Arena(id.toLowerCase(Locale.ROOT), game, require(s, "world"), s.getBoolean("enabled", false),
                ArenaPoint.parse(require(s, "center")), parseCuboid(require(s, "bounds")),
                ArenaPoint.parse(require(s, "spectator")), points, regions, options, parseProfile(s));
    }

    /** Size data of an arena; everything missing keeps the meaning it had before sizes existed. */
    private static ArenaProfile parseProfile(ConfigurationSection s) {
        String rawSize = s.getString("size");
        ArenaSize size = rawSize == null ? ArenaSize.ANY : ArenaSize.parse(rawSize).orElseThrow(
                () -> new IllegalArgumentException("size must be SMALL, MEDIUM, LARGE or ANY but was '" + rawSize + "'"));
        Set<String> tags = new TreeSet<>();
        for (String tag : s.getStringList("tags")) {
            tags.add(tag.trim().toLowerCase(Locale.ROOT));
        }
        return new ArenaProfile(s.getString("display-name"), size, s.getInt("min-players", 0), s.getInt("max-players", 0),
                s.getInt("recommended-players", 0), s.getDouble("selection-weight", 1.0), tags,
                ArenaProfile.CURRENT_VERSION);
    }

    private static String require(ConfigurationSection s, String key) {
        String value = s.getString(key);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("missing '" + key + "'");
        }
        return value;
    }

    public static Cuboid parseCuboid(String raw) {
        String[] p = raw.split(",");
        if (p.length != 6) {
            throw new IllegalArgumentException("region must be x1,y1,z1,x2,y2,z2 but was '" + raw + "'");
        }
        return Cuboid.of(Integer.parseInt(p[0].trim()), Integer.parseInt(p[1].trim()), Integer.parseInt(p[2].trim()),
                Integer.parseInt(p[3].trim()), Integer.parseInt(p[4].trim()), Integer.parseInt(p[5].trim()));
    }

    public static String formatCuboid(Cuboid c) {
        return c.minX() + "," + c.minY() + "," + c.minZ() + "," + c.maxX() + "," + c.maxY() + "," + c.maxZ();
    }

    static String serialize(Collection<Arena> arenas) {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().setHeader(List.of(
                "Arcade arenas. Managed by /minigame setup - edit by hand only while the server is stopped.",
                "Points are x,y,z,yaw,pitch. Regions are x1,y1,z1,x2,y2,z2 (inclusive block coordinates).",
                "size is SMALL, MEDIUM, LARGE or ANY. min-players, max-players and recommended-players are optional:",
                "without them the range of the size category applies (docs/SMART_ARENA_SYSTEM.md)."));
        for (Arena a : arenas) {
            String base = "arenas." + a.id() + ".";
            yaml.set(base + "game", a.gameId());
            yaml.set(base + "world", a.worldName());
            yaml.set(base + "enabled", a.enabled());
            yaml.set(base + "center", a.center().serialize());
            yaml.set(base + "bounds", formatCuboid(a.bounds()));
            yaml.set(base + "spectator", a.spectator().serialize());
            a.points().forEach((k, v) -> yaml.set(base + "points." + k, v.stream().map(ArenaPoint::serialize).toList()));
            a.regions().forEach((k, v) -> yaml.set(base + "regions." + k, v.stream().map(ArenaManager::formatCuboid).toList()));
            a.options().forEach((k, v) -> yaml.set(base + "options." + k, v));
            ArenaProfile p = a.profile();
            yaml.set(base + "setup-version", ArenaProfile.CURRENT_VERSION);
            yaml.set(base + "size", p.size().name());
            if (p.displayName() != null && !p.displayName().isBlank()) {
                yaml.set(base + "display-name", p.displayName());
            }
            if (p.minPlayers() > 0) {
                yaml.set(base + "min-players", p.minPlayers());
            }
            if (p.maxPlayers() > 0) {
                yaml.set(base + "max-players", p.maxPlayers());
            }
            if (p.recommendedPlayers() > 0) {
                yaml.set(base + "recommended-players", p.recommendedPlayers());
            }
            if (p.weight() != 1.0) {
                yaml.set(base + "selection-weight", p.weight());
            }
            if (!p.tags().isEmpty()) {
                yaml.set(base + "tags", new ArrayList<>(p.tags()));
            }
        }
        return yaml.saveToString();
    }

    /** Serialises on the main thread, writes on the IO thread. */
    public CompletableFuture<Void> save() {
        String document = serialize(arenas.values());
        return CompletableFuture.runAsync(() -> {
            try {
                File parent = file.getParentFile();
                if (parent != null) {
                    Files.createDirectories(parent.toPath());
                }
                File tmp = new File(file.getPath() + ".tmp");
                Files.writeString(tmp.toPath(), document, StandardCharsets.UTF_8);
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException ex) {
                throw new UncheckedIOException("Could not save arenas.yml", ex);
            }
        }, io);
    }

    public Optional<Arena> get(String id) {
        return id == null ? Optional.empty() : Optional.ofNullable(arenas.get(id.toLowerCase(Locale.ROOT)));
    }

    public Collection<Arena> all() {
        return Collections.unmodifiableCollection(arenas.values());
    }

    public List<Arena> forGame(String gameId) {
        return arenas.values().stream().filter(a -> a.gameId().equals(gameId)).toList();
    }

    public void put(Arena arena) {
        arenas.put(arena.id(), arena);
    }

    public boolean remove(String id) {
        return arenas.remove(id.toLowerCase(Locale.ROOT)) != null;
    }

    public ValidationReport validate(ArenaDraft draft) {
        GameDefinition def = games.find(draft.gameId()).orElse(null);
        if (def == null) {
            String why = LegacyGames.removed(draft.gameId())
                    ? "the game '" + draft.gameId() + "' was removed; this arena is kept but never used"
                    : "unknown game '" + draft.gameId() + "'";
            return new ValidationReport(draft.id()).fail("game registered", why);
        }
        ValidationReport report = ArenaValidator.validateStructure(draft, def.requirements());
        ArenaValidator.validateWorld(draft, draft.worldName() == null ? null : Bukkit.getWorld(draft.worldName()), report);
        validateCapacity(draft, report);
        validateOverlap(draft, report);
        return report;
    }

    private void validateCapacity(ArenaDraft draft, ValidationReport report) {
        List<String> problems = draft.profile().problems();
        Capacity capacity = capacityOf(draft.gameId(), draft.profile());
        GameSettings settings = settingsFor.apply(draft.gameId());
        if (problems.isEmpty() && capacity.min() > capacity.max()) {
            problems = List.of("minimum " + capacity.min() + " is above maximum " + capacity.max());
        }
        if (problems.isEmpty() && settings != null && capacity.max() < settings.minPlayers()) {
            problems = List.of("holds at most " + capacity.max() + " players, but the game needs at least "
                    + settings.minPlayers() + " to start");
        }
        if (!problems.isEmpty()) {
            report.fail("player capacity configured", String.join("; ", problems));
            return;
        }
        report.ok("player capacity configured");
        int spawns = draft.allPoints().getOrDefault(Arena.SPAWNS, List.of()).size();
        if (spawns > 0 && spawns < capacity.max()) {
            report.warn("enough spawn points", capacity.max() + " players fit but there are " + spawns
                    + " spawn points, so players would share them");
        }
    }

    private void validateOverlap(ArenaDraft draft, ValidationReport report) {
        Arena self = draft.bounds() == null || draft.worldName() == null || draft.center() == null || draft.spectator() == null
                ? null : draft.build().orElse(null);
        if (self == null) {
            return;
        }
        for (Arena other : arenas.values()) {
            if (!other.id().equals(self.id()) && other.overlaps(self)) {
                report.warn("no overlap with other arenas", "shares blocks with " + other.id()
                        + "; they will never run at the same time");
                return;
            }
        }
    }

    public ValidationReport validate(Arena arena) {
        return validate(arena.toDraft());
    }

    /** Arenas that can host the game right now. */
    public List<Arena> available(String gameId) {
        List<Arena> out = new ArrayList<>();
        for (Arena arena : forGame(gameId)) {
            if (unavailableReason(arena, null) == null) {
                out.add(arena);
            }
        }
        return out;
    }

    /** Why the arena cannot be chosen now, or null if it can. An arena held by {@code heldBy} counts as free. */
    private String unavailableReason(Arena arena, String heldBy) {
        if (!arena.enabled()) {
            return "disabled";
        }
        if (!arena.id().equals(heldBy) && (inUse.contains(arena.id()) || overlapsArenaInUse(arena, heldBy))) {
            return "in use";
        }
        if (Bukkit.getWorld(arena.worldName()) == null) {
            return "world '" + arena.worldName() + "' is not loaded";
        }
        GameDefinition def = games.find(arena.gameId()).orElse(null);
        if (def == null) {
            return LegacyGames.removed(arena.gameId()) ? "its game was removed" : "game is not registered";
        }
        ValidationReport report = ArenaValidator.validateStructure(arena.toDraft(), def.requirements());
        if (!report.isValid()) {
            return "not valid: " + report.failures().get(0).label();
        }
        List<String> problems = arena.profile().problems();
        return problems.isEmpty() ? null : "not valid: " + problems.get(0);
    }

    private boolean overlapsArenaInUse(Arena arena, String ignore) {
        for (String id : inUse) {
            Arena other = arenas.get(id);
            if (other != null && !id.equals(ignore) && !id.equals(arena.id()) && other.overlaps(arena)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The player range of an arena: its own values, else those of its size category, within the game's limits
     * and what the game says the arena's layout holds.
     */
    public Capacity capacityOf(Arena arena) {
        Capacity configured = capacityOf(arena.gameId(), arena.profile());
        GameDefinition def = games.find(arena.gameId()).orElse(null);
        int layout = def == null ? Integer.MAX_VALUE : def.arenaCapacity().applyAsInt(arena);
        return layout >= configured.max() ? configured : new Capacity(configured.min(), Math.max(0, layout));
    }

    private Capacity capacityOf(String gameId, ArenaProfile profile) {
        GameSettings settings = settingsFor.apply(gameId);
        int gameMin = settings == null ? 1 : settings.minPlayers();
        int gameMax = settings == null ? ArenaProfile.MAX_CAPACITY : settings.maxPlayers();
        int min;
        int max;
        if (profile.size() == ArenaSize.ANY) {
            min = gameMin;
            max = gameMax;
        } else {
            SelectionRules.Range range = rulesFor.apply(gameId).ranges().get(profile.size());
            min = range.min();
            max = range.max();
        }
        if (profile.minPlayers() > 0) {
            min = profile.minPlayers();
        }
        if (profile.maxPlayers() > 0) {
            max = profile.maxPlayers();
        }
        return new Capacity(min, Math.min(max, gameMax));
    }

    /**
     * Chooses the arena for this many players among the free, valid arenas of the game.
     *
     * @param heldBy the arena the asking session already holds, which counts as free
     */
    public Decision select(String gameId, int players, String heldBy, Random random) {
        SelectionRules rules = rulesFor.apply(gameId);
        Map<String, String> rejected = new LinkedHashMap<>();
        List<ArenaSelector.Candidate> candidates = new ArrayList<>();
        for (Arena arena : forGame(gameId)) {
            String reason = unavailableReason(arena, heldBy);
            if (reason != null) {
                rejected.put(arena.id(), reason);
                continue;
            }
            Capacity capacity = capacityOf(arena);
            candidates.add(new ArenaSelector.Candidate(arena.id(), arena.profile().size(), capacity.min(), capacity.max(),
                    arena.profile().recommendedPlayers(), arena.profile().weight()));
        }
        Deque<String> played = recent.getOrDefault(gameId, new ArrayDeque<>());
        ArenaSelector.Result result = ArenaSelector.select(candidates, players, rules, List.copyOf(played), random);
        rejected.putAll(result.rejected());
        return new Decision(result.arenaId().flatMap(this::get), result.fit(), result.preferredSize(), rejected);
    }

    /** An arena to hold while the queue is open: free, valid, and the smallest, so larger ones stay free. */
    public Optional<Arena> reserveCandidate(String gameId, Random random) {
        List<Arena> options = new ArrayList<>(available(gameId));
        if (options.isEmpty()) {
            return Optional.empty();
        }
        Collections.shuffle(options, random);
        return options.stream().min(Comparator.comparingInt(a -> capacityOf(a).max()));
    }

    /** Most players any arena could take now, for the queue limit. Never above the game's own limit. */
    public int largestCapacity(String gameId, String heldBy) {
        GameSettings settings = settingsFor.apply(gameId);
        int best = 0;
        for (Arena arena : forGame(gameId)) {
            if (unavailableReason(arena, heldBy) == null) {
                best = Math.max(best, capacityOf(arena).max());
            }
        }
        return best > 0 ? best : settings == null ? ArenaProfile.MAX_CAPACITY : settings.maxPlayers();
    }

    public Optional<Arena> pickFor(String gameId, Random random) {
        List<Arena> options = available(gameId);
        if (options.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(options.get(random.nextInt(options.size())));
    }

    /** Remembers the arena a match of the game was locked in on, for the repeat avoidance. */
    public void recordPlayed(String gameId, String arenaId) {
        Deque<String> played = recent.computeIfAbsent(gameId, k -> new ArrayDeque<>());
        played.remove(arenaId);
        played.addFirst(arenaId);
        int keep = Math.max(1, rulesFor.apply(gameId).historySize());
        while (played.size() > keep) {
            played.removeLast();
        }
    }

    public List<String> recentlyPlayed(String gameId) {
        return List.copyOf(recent.getOrDefault(gameId, new ArrayDeque<>()));
    }

    /** Staff choice for the game's next event, or clears it with null. */
    public void forceNext(String gameId, String arenaId) {
        if (arenaId == null) {
            forcedNext.remove(gameId);
        } else {
            forcedNext.put(gameId, arenaId);
        }
    }

    public String forcedNext(String gameId) {
        return forcedNext.get(gameId);
    }

    /** Takes the staff choice for the next event, if there is one. */
    public Optional<Arena> takeForcedNext(String gameId) {
        String id = forcedNext.remove(gameId);
        return id == null ? Optional.empty() : get(id);
    }

    /**
     * Reserves an arena for one session. Refused if it is reserved already, or if it shares blocks with
     * a reserved arena: two matches cannot use the same blocks. The server thread is the only caller,
     * so this check and the reservation cannot be separated by another session.
     */
    public boolean lock(String arenaId) {
        if (inUse.contains(arenaId)) {
            return false;
        }
        Arena arena = arenas.get(arenaId);
        if (arena != null && overlapsArenaInUse(arena, null)) {
            return false;
        }
        return inUse.add(arenaId);
    }

    /** Moves a session's reservation to another arena; on failure it keeps the one it had. */
    public boolean moveLock(String fromId, String toId) {
        if (fromId.equals(toId)) {
            return true;
        }
        if (inUse.contains(toId)) {
            return false;
        }
        Arena target = arenas.get(toId);
        if (target != null && overlapsArenaInUse(target, fromId)) {
            return false;
        }
        inUse.remove(fromId);
        inUse.add(toId);
        return true;
    }

    public void release(String arenaId) {
        inUse.remove(arenaId);
    }

    public boolean isInUse(String arenaId) {
        return inUse.contains(arenaId);
    }
}
