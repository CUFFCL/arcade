package com.cuffcl.arcade.config;

import com.cuffcl.arcade.arena.ArenaSize;
import com.cuffcl.arcade.arena.selection.SelectionRules;
import com.cuffcl.arcade.cinematic.CinematicPreference;
import com.cuffcl.arcade.fx.EffectsProfile;
import com.cuffcl.arcade.fx.PerformanceGovernor;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Immutable view of {@code config.yml}. */
public record ArcadeSettings(
        Branding branding,
        boolean debug,
        Scheduler scheduler,
        Queue queue,
        Session session,
        Latency latency,
        Cinematics cinematics,
        Effects effects,
        Guards guards,
        Storage storage,
        Commands commands,
        SelectionRules arenaSelection,
        PerformanceGovernor.Settings performance) {

    public record Branding(String name, String eventTitle, String prefix) { }

    public record Scheduler(boolean enabled, int minIntervalMinutes, int maxIntervalMinutes, int minOnlinePlayers,
                            int historySize, double repeatPenalty) { }

    public record Queue(int durationSeconds, List<Integer> reminderSeconds, int extensionSeconds, int maxExtensions,
                        boolean broadcastInvitation, Set<String> allowedWorlds, Set<String> blockedWorlds,
                        boolean denyWhileFalling, boolean showBossBar) { }

    public record Session(int maxConcurrent, int loadingMaxSeconds, int countdownSeconds, int resultsSeconds,
                          int hardCapSeconds, int preparingTimeoutSeconds, int restoreTimeoutSeconds,
                          int minimumReadyTicks,
                          int syncPauseTicks) { }

    public record Latency(int maxCompensationMillis) {
        public int maxCompensationTicks() {
            return Math.max(0, maxCompensationMillis / 50);
        }
    }

    public record Cinematics(boolean enabled, CinematicPreference defaultMode, double skipThreshold,
                             int doubleSneakWindowMillis, boolean cameraMode, int maxSeconds, int preRollTicks) { }

    public record Effects(EffectsProfile defaultProfile, int particleBudgetPerTick, int maxDisplayEntities) { }

    public enum TeleportPolicy { LEAVE_MATCH, CANCEL }

    public record Guards(Set<String> allowedCommands, TeleportPolicy externalTeleportPolicy,
                         int spectatorBoundsMargin) { }

    public enum StorageType { SQLITE, MYSQL, MEMORY }

    public record Storage(StorageType type, String sqliteFile, String mysqlHost, int mysqlPort, String mysqlDatabase,
                          String mysqlUsername, String mysqlPassword, boolean mysqlUseSsl, String tablePrefix,
                          int autosaveSeconds) { }

    public record Commands(List<String> joinAliases, List<String> menuAliases) { }

    public static ArcadeSettings load(ConfigReader root) {
        ConfigReader b = root.child("branding");
        Branding branding = new Branding(
                b.getString("name", "ARCADE"),
                b.getString("event-title", "ARCADE EVENT"),
                b.getString("prefix", "<gradient:#ffb347:#ff5e62><bold>ARCADE</bold></gradient> <dark_gray>»</dark_gray> "));

        ConfigReader s = root.child("scheduler");
        int minInterval = s.getInt("min-interval-minutes", 10, 1, 1440);
        int maxInterval = s.getInt("max-interval-minutes", 20, 1, 1440);
        if (maxInterval < minInterval) {
            s.warn("max-interval-minutes", "is lower than min-interval-minutes; using min interval for both");
            maxInterval = minInterval;
        }
        Scheduler scheduler = new Scheduler(
                s.getBoolean("enabled", true), minInterval, maxInterval,
                s.getInt("min-online-players", 4, 1, 10_000),
                s.getInt("history-size", 3, 0, 20),
                s.getDouble("repeat-penalty", 0.15, 0.0, 1.0));

        ConfigReader q = root.child("queue");
        Queue queue = new Queue(
                q.getInt("duration-seconds", 30, 5, 600),
                reminders(q),
                q.getInt("extension-seconds", 15, 0, 300),
                q.getInt("max-extensions", 1, 0, 5),
                q.getBoolean("broadcast-invitation", true),
                lowerSet(q.getStringList("allowed-worlds", List.of())),
                lowerSet(q.getStringList("blocked-worlds", List.of())),
                q.getBoolean("deny-while-falling", true),
                q.getBoolean("show-boss-bar", true));

        ConfigReader se = root.child("session");
        Session session = new Session(
                se.getInt("max-concurrent", 1, 1, 16),
                se.getInt("loading-max-seconds", 10, 1, 30),
                se.getInt("countdown-seconds", 5, 3, 10),
                se.getInt("results-seconds", 6, 2, 15),
                se.getInt("hard-cap-seconds", 300, 60, 900),
                se.getInt("preparing-timeout-seconds", 10, 2, 60),
                se.getInt("restore-timeout-seconds", 15, 5, 120),
                se.getInt("minimum-ready-ticks", 10, 0, 100),
                se.getInt("sync-pause-ticks", 10, 0, 60));

        Latency latency = new Latency(root.child("latency").getInt("max-compensation-ms", 150, 0, 500));

        ConfigReader c = root.child("cinematics");
        Cinematics cinematics = new Cinematics(
                c.getBoolean("enabled", true),
                c.getEnum("default-mode", CinematicPreference.class, CinematicPreference.FIRST),
                c.getDouble("skip-threshold", 0.5, 0.1, 1.0),
                c.getInt("double-sneak-window-ms", 450, 150, 2000),
                c.getBoolean("camera", true),
                c.getInt("max-seconds", 18, 3, 30),
                c.getInt("pre-roll-ticks", 15, 0, 60));

        ConfigReader e = root.child("effects");
        Effects effects = new Effects(
                e.getEnum("default-profile", EffectsProfile.class, EffectsProfile.NORMAL),
                e.getInt("particle-budget-per-tick", 120, 20, 2_000),
                e.getInt("max-display-entities", 160, 16, 2_000));

        ConfigReader g = root.child("guards");
        Guards guards = new Guards(
                lowerSet(g.getStringList("allowed-commands", List.of("minigame", "mg", "arcade", "minigames", "join",
                        "msg", "tell", "r", "w", "reply"))),
                g.getEnum("external-teleport-policy", TeleportPolicy.class, TeleportPolicy.LEAVE_MATCH),
                g.getInt("spectator-bounds-margin", 12, 0, 256));

        ConfigReader st = root.child("storage");
        ConfigReader my = st.child("mysql");
        Storage storage = new Storage(
                st.getEnum("type", StorageType.class, StorageType.SQLITE),
                sanitizeFileName(st.getString("sqlite-file", "arcade.db"), st),
                my.getString("host", "localhost"),
                my.getInt("port", 3306, 1, 65535),
                my.getString("database", "arcade"),
                my.getString("username", "arcade"),
                my.getString("password", ""),
                my.getBoolean("use-ssl", false),
                sanitizePrefix(st.getString("table-prefix", "arcade_"), st),
                st.getInt("autosave-seconds", 60, 10, 3600));

        ConfigReader cmd = root.child("commands");
        Commands commands = new Commands(
                cmd.getStringList("join-aliases", List.of("event")),
                cmd.getStringList("menu-aliases", List.of("arcade", "events")));

        ConfigReader pf = root.child("performance");
        PerformanceGovernor.Settings pd = PerformanceGovernor.Settings.defaults();
        double high = pf.getDouble("adaptive-mspt-high", pd.msptHigh(), 10, 50);
        PerformanceGovernor.Settings performance = new PerformanceGovernor.Settings(
                pf.getEnum("profile", PerformanceGovernor.Level.class, pd.profile()),
                pf.getBoolean("adaptive", pd.adaptive()),
                high,
                Math.min(high, pf.getDouble("adaptive-mspt-recover", pd.msptRecover(), 5, 50)),
                pf.getInt("adaptive-seconds", pd.sustainSeconds(), 3, 120),
                pf.getInt("adaptive-hold-seconds", pd.holdSeconds(), 10, 600));

        return new ArcadeSettings(branding, root.getBoolean("debug", false), scheduler, queue, session, latency,
                cinematics, effects, guards, storage, commands, arenaSelection(root.child("arena-selection")), performance);
    }

    private static SelectionRules arenaSelection(ConfigReader a) {
        SelectionRules d = SelectionRules.defaults();
        Map<ArenaSize, SelectionRules.Range> ranges = new EnumMap<>(d.ranges());
        ranges.putAll(sizeRanges(a.child("default-size-ranges"), d.ranges()));
        return new SelectionRules(
                a.getBoolean("enabled", d.enabled()),
                a.getEnum("missing-size-policy", SelectionRules.MissingSizePolicy.class, d.missingSizePolicy()),
                a.getEnum("selection-strategy", SelectionRules.Strategy.class, d.strategy()),
                a.getBoolean("avoid-repeating-last-arena", d.avoidRepeat()),
                a.getBoolean("allow-manual-override", d.allowManualOverride()),
                a.getInt("history-size", d.historySize(), 1, 50),
                a.getDouble("repeat-penalty", d.repeatPenalty(), 0, 1),
                a.getBoolean("announce-arena", d.announce()),
                ranges);
    }

    /** Reads the sizes present in the section; each one falls back to {@code base} when it is wrong. */
    public static Map<ArenaSize, SelectionRules.Range> sizeRanges(ConfigReader section,
            Map<ArenaSize, SelectionRules.Range> base) {
        Map<ArenaSize, SelectionRules.Range> out = new EnumMap<>(ArenaSize.class);
        for (ArenaSize size : new ArenaSize[] {ArenaSize.SMALL, ArenaSize.MEDIUM, ArenaSize.LARGE}) {
            if (!section.has(size.name())) {
                continue;
            }
            ConfigReader r = section.child(size.name());
            SelectionRules.Range fallback = base.get(size);
            int min = r.getInt("min-players", fallback.min(), 1, 500);
            int max = r.getInt("max-players", fallback.max(), 1, 500);
            if (min > max) {
                section.warn(size.name(), "min-players is above max-players; using " + fallback.min() + "-" + fallback.max());
                continue;
            }
            out.put(size, new SelectionRules.Range(min, max));
        }
        for (String key : section.keys()) {
            if (ArenaSize.parse(key).filter(s -> s != ArenaSize.ANY).isEmpty()) {
                section.warn(key, "unknown size; use SMALL, MEDIUM or LARGE");
            }
        }
        return out;
    }

    private static List<Integer> reminders(ConfigReader q) {
        List<Integer> out = new ArrayList<>();
        for (String raw : q.getStringList("reminder-seconds", List.of("15", "5"))) {
            try {
                int value = Integer.parseInt(raw.trim());
                if (value > 0) {
                    out.add(value);
                } else {
                    q.warn("reminder-seconds", "ignoring non-positive value " + value);
                }
            } catch (NumberFormatException ex) {
                q.warn("reminder-seconds", "'" + raw + "' is not a whole number and was ignored");
            }
        }
        return List.copyOf(out);
    }

    private static Set<String> lowerSet(List<String> values) {
        return values.stream().map(v -> v.toLowerCase(Locale.ROOT).trim()).filter(v -> !v.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }

    /** The SQLite database must stay inside the plugin folder: a plain file name, no paths. */
    static String sanitizeFileName(String name, ConfigReader reader) {
        if (!name.matches("[A-Za-z0-9_-][A-Za-z0-9_.-]{0,63}") || name.contains("..")) {
            reader.warn("sqlite-file", "must be a plain file name inside the plugin folder; using 'arcade.db'");
            return "arcade.db";
        }
        return name;
    }

    private static String sanitizePrefix(String prefix, ConfigReader reader) {
        if (!prefix.matches("[A-Za-z0-9_]{0,24}")) {
            reader.warn("table-prefix", "may only contain letters, digits and underscores; using 'arcade_'");
            return "arcade_";
        }
        return prefix;
    }
}
