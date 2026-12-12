package com.cuffcl.arcade.config;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.Tag;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.configuration.ConfigurationSection;

/**
 * MiniMessage backed message catalogue. User overrides from {@code messages.yml} are layered on
 * top of the defaults bundled in the jar, so a missing key never produces a blank message.
 */
public final class Messages {

    private static final MiniMessage MINI = MiniMessage.miniMessage();

    private final Map<String, Object> entries;
    private final TagResolver globals;
    private final Logger logger;
    private final Set<String> reportedMissing = new HashSet<>();

    public Messages(ConfigurationSection defaults, ConfigurationSection overrides, ArcadeSettings.Branding branding,
                    Logger logger) {
        this.logger = logger;
        Map<String, Object> merged = new HashMap<>();
        flatten(defaults, merged);
        flatten(overrides, merged);
        this.entries = Map.copyOf(merged);
        this.globals = TagResolver.resolver(
                Placeholder.parsed("prefix", branding.prefix()),
                Placeholder.unparsed("brand", branding.name()),
                Placeholder.unparsed("event_title", branding.eventTitle()),
                TagResolver.resolver("sym", (args, context) -> Tag.preProcessParsed(symbol(args.popOr("sym needs a name").value()))));
    }

    private static void flatten(ConfigurationSection section, Map<String, Object> out) {
        if (section == null) {
            return;
        }
        for (String key : section.getKeys(true)) {
            if (section.isConfigurationSection(key)) {
                continue;
            }
            Object value = section.get(key);
            if (value instanceof List<?> list) {
                List<String> lines = new ArrayList<>();
                for (Object o : list) {
                    lines.add(String.valueOf(o));
                }
                out.put(key, List.copyOf(lines));
            } else if (value != null) {
                out.put(key, String.valueOf(value));
            }
        }
    }

    /**
     * A configurable symbol ({@code <sym:trophy>}): {@code symbols.<name>} from messages.yml, or
     * {@code symbols-text.<name>} when {@code symbol-style: text} (for fonts that cannot show emoji).
     */
    public String symbol(String name) {
        Object value = null;
        if ("text".equalsIgnoreCase(String.valueOf(entries.getOrDefault("symbol-style", "symbols")))) {
            value = entries.get("symbols-text." + name);
        }
        if (value == null) {
            value = entries.get("symbols." + name);
        }
        return value == null ? "" : String.valueOf(value);
    }

    public static TagResolver ph(String name, Object value) {
        return Placeholder.unparsed(name, String.valueOf(value));
    }

    public static TagResolver comp(String name, Component value) {
        return Placeholder.component(name, value);
    }

    public static Component parse(String miniMessage, TagResolver... resolvers) {
        return MINI.deserialize(miniMessage, resolvers);
    }

    public boolean has(String key) {
        return entries.containsKey(key);
    }

    public String raw(String key) {
        Object value = entries.get(key);
        if (value == null) {
            reportMissing(key);
            return key;
        }
        if (value instanceof List<?> list) {
            return String.join("<newline>", list.stream().map(String::valueOf).toList());
        }
        return (String) value;
    }

    public Component get(String key, TagResolver... resolvers) {
        return MINI.deserialize(raw(key), TagResolver.resolver(TagResolver.resolver(resolvers), globals));
    }

    public Component prefixed(String key, TagResolver... resolvers) {
        return MINI.deserialize("<prefix>" + raw(key), TagResolver.resolver(TagResolver.resolver(resolvers), globals));
    }

    public List<Component> lines(String key, TagResolver... resolvers) {
        Object value = entries.get(key);
        if (value == null) {
            reportMissing(key);
            return List.of(Component.text(key));
        }
        List<String> raw = value instanceof List<?> list ? list.stream().map(String::valueOf).toList()
                : List.of((String) value);
        TagResolver all = TagResolver.resolver(TagResolver.resolver(resolvers), globals);
        List<Component> out = new ArrayList<>(raw.size());
        for (String line : raw) {
            out.add(MINI.deserialize(line, all));
        }
        return out;
    }

    public Set<String> keys() {
        return entries.keySet();
    }

    private void reportMissing(String key) {
        if (logger != null && reportedMissing.add(key)) {
            logger.warning("Missing message key '" + key + "' in messages.yml and bundled defaults");
        }
    }
}
