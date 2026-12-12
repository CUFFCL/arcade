package com.cuffcl.arcade.reward.studio;

import com.cuffcl.arcade.game.LegacyGames;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * Every Reward Studio reward: per game, plus global defaults that every game uses unless it opts
 * out. Immutable; each edit makes a new instance.
 */
public final class StudioConfig {

    /** The scope holding rewards that apply to every game. */
    public static final String DEFAULTS = "_defaults";

    /** Rewards of one game (or the defaults), by condition key. */
    public record Scope(boolean useDefaults, Map<String, List<StudioReward>> rewards) {

        public Scope {
            Map<String, List<StudioReward>> copy = new LinkedHashMap<>();
            rewards.forEach((k, v) -> {
                if (!v.isEmpty()) {
                    copy.put(k, List.copyOf(v));
                }
            });
            rewards = Collections.unmodifiableMap(copy);
        }

        public List<StudioReward> under(RewardCondition condition) {
            return rewards.getOrDefault(condition.key(), List.of());
        }

        public int count() {
            return rewards.values().stream().mapToInt(List::size).sum();
        }
    }

    private static final Scope EMPTY = new Scope(true, Map.of());
    private final Map<String, Scope> scopes;

    public StudioConfig(Map<String, Scope> scopes) {
        this.scopes = Map.copyOf(scopes);
    }

    public static StudioConfig empty() {
        return new StudioConfig(Map.of());
    }

    public Scope scope(String id) {
        return scopes.getOrDefault(id, EMPTY);
    }

    public Map<String, Scope> scopes() {
        return scopes;
    }

    // ------------------------------------------------------------------ edits

    public StudioConfig editRewards(String scopeId, RewardCondition condition, UnaryOperator<List<StudioReward>> edit) {
        Scope s = scope(scopeId);
        Map<String, List<StudioReward>> rewards = new LinkedHashMap<>(s.rewards());
        List<StudioReward> list = edit.apply(new ArrayList<>(rewards.getOrDefault(condition.key(), List.of())));
        rewards.put(condition.key(), list);
        return with(scopeId, new Scope(s.useDefaults(), rewards));
    }

    public StudioConfig setUseDefaults(String scopeId, boolean value) {
        Scope s = scope(scopeId);
        return with(scopeId, new Scope(value, s.rewards()));
    }

    private StudioConfig with(String scopeId, Scope scope) {
        Map<String, Scope> copy = new LinkedHashMap<>(scopes);
        copy.put(scopeId, scope);
        return new StudioConfig(copy);
    }

    // ------------------------------------------------------------------ YAML

    /** Reads the file's text; rewards that do not validate are skipped and reported. */
    public static StudioConfig load(YamlConfiguration yaml, List<String> issues) {
        Map<String, Scope> scopes = new LinkedHashMap<>();
        ConfigurationSection games = yaml.getConfigurationSection("games");
        if (games == null) {
            return empty();
        }
        for (String savedId : games.getKeys(false)) {
            ConfigurationSection sec = games.getConfigurationSection(savedId);
            // rewards of a renamed game carry over to its new id, unless that id has rewards of its own
            String scopeId = LegacyGames.current(savedId);
            if (sec == null || !scopeId.equals(savedId) && games.isConfigurationSection(scopeId)) {
                continue;
            }
            Map<String, List<StudioReward>> rewards = new LinkedHashMap<>();
            for (String key : sec.getKeys(false)) {
                if (key.equals("use-defaults")) {
                    continue;
                }
                RewardCondition condition = RewardCondition.parse(key);
                if (condition == null) {
                    issues.add(scopeId + "." + key + ": unknown condition");
                    continue;
                }
                List<StudioReward> list = new ArrayList<>();
                for (Map<?, ?> raw : sec.getMapList(key)) {
                    StudioReward r = fromMap(raw);
                    List<String> problems = r == null ? List.of("unreadable") : r.problems();
                    if (!problems.isEmpty()) {
                        issues.add(scopeId + "." + key + "." + (r == null ? "?" : r.id()) + ": " + String.join("; ", problems));
                        continue;
                    }
                    list.add(r);
                }
                rewards.put(condition.key(), list);
            }
            scopes.put(scopeId, new Scope(sec.getBoolean("use-defaults", true), rewards));
        }
        return new StudioConfig(scopes);
    }

    public YamlConfiguration toYaml() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().setHeader(List.of("Arcade - Reward Studio rewards.",
                "Edit these in game with /minigame rewards. Saved automatically; a backup of the previous",
                "version is kept as reward-studio.yml.bak."));
        yaml.set("version", 1);
        for (Map.Entry<String, Scope> e : scopes.entrySet()) {
            String base = "games." + e.getKey();
            yaml.set(base + ".use-defaults", e.getValue().useDefaults());
            for (Map.Entry<String, List<StudioReward>> c : e.getValue().rewards().entrySet()) {
                List<Map<String, Object>> list = new ArrayList<>();
                for (StudioReward r : c.getValue()) {
                    list.add(toMap(r));
                }
                yaml.set(base + "." + c.getKey(), list);
            }
        }
        return yaml;
    }

    private static Map<String, Object> toMap(StudioReward r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.id());
        m.put("type", r.type().name());
        if (!r.label().isEmpty()) {
            m.put("name", r.label());
        }
        m.put("enabled", r.enabled());
        m.put("amount", r.amount());
        m.put("chance", r.chance());
        String dataKey = switch (r.type()) {
            case ITEM -> "item";
            case PERMISSION -> "permission";
            case CONSOLE_COMMAND, PLAYER_COMMAND -> "command";
            case CUSTOM_ACTION -> "action";
            default -> null;
        };
        if (dataKey != null) {
            m.put(dataKey, r.data());
        }
        if (!r.params().isEmpty()) {
            m.put("params", new LinkedHashMap<>(r.params()));
        }
        return m;
    }

    private static StudioReward fromMap(Map<?, ?> m) {
        try {
            RewardType type = RewardType.parse(String.valueOf(m.get("type")));
            if (type == null) {
                return null;
            }
            String data = "";
            for (String k : List.of("item", "permission", "command", "action")) {
                if (m.get(k) != null) {
                    data = String.valueOf(m.get(k));
                }
            }
            Map<String, String> params = new LinkedHashMap<>();
            if (m.get("params") instanceof Map<?, ?> p) {
                p.forEach((k, v) -> params.put(String.valueOf(k), String.valueOf(v)));
            }
            Object enabled = m.get("enabled");
            return new StudioReward(String.valueOf(m.get("id")), type, m.get("name") == null ? "" : String.valueOf(m.get("name")),
                    enabled == null || Boolean.parseBoolean(String.valueOf(enabled)),
                    m.get("amount") == null ? 1 : Long.parseLong(String.valueOf(m.get("amount"))),
                    m.get("chance") == null ? 1.0 : Double.parseDouble(String.valueOf(m.get("chance"))), data, params);
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
