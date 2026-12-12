package com.cuffcl.arcade.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;

/**
 * Typed, validating view over a configuration section. Out of range or malformed values fall
 * back to the supplied default and are reported through {@link ConfigIssues}.
 */
public final class ConfigReader {

    private final ConfigurationSection section;
    private final String file;
    private final String prefix;
    private final ConfigIssues issues;

    public ConfigReader(ConfigurationSection section, String file, ConfigIssues issues) {
        this(section == null ? new MemoryConfiguration() : section, file, "", issues);
    }

    private ConfigReader(ConfigurationSection section, String file, String prefix, ConfigIssues issues) {
        this.section = section;
        this.file = file;
        this.prefix = prefix;
        this.issues = issues;
    }

    public ConfigReader child(String path) {
        ConfigurationSection child = section.getConfigurationSection(path);
        if (child == null) {
            child = new MemoryConfiguration();
        }
        return new ConfigReader(child, file, full(path) + ".", issues);
    }

    public boolean has(String path) {
        return section.contains(path);
    }

    public Set<String> keys() {
        return section.getKeys(false);
    }

    public ConfigurationSection raw() {
        return section;
    }

    public ConfigIssues issues() {
        return issues;
    }

    public String file() {
        return file;
    }

    public String full(String path) {
        return prefix + path;
    }

    public int getInt(String path, int def, int min, int max) {
        if (!section.contains(path)) {
            return def;
        }
        Object value = section.get(path);
        if (!(value instanceof Number number) || number.doubleValue() != Math.rint(number.doubleValue())) {
            issues.warn(file, full(path), "expected a whole number but found '" + value + "', using " + def);
            return def;
        }
        int v = number.intValue();
        if (v < min || v > max) {
            issues.warn(file, full(path), "value " + v + " is outside " + min + ".." + max + ", using " + def);
            return def;
        }
        return v;
    }

    public double getDouble(String path, double def, double min, double max) {
        if (!section.contains(path)) {
            return def;
        }
        Object value = section.get(path);
        if (!(value instanceof Number number) || !Double.isFinite(number.doubleValue())) {
            issues.warn(file, full(path), "expected a number but found '" + value + "', using " + def);
            return def;
        }
        double v = number.doubleValue();
        if (v < min || v > max) {
            issues.warn(file, full(path), "value " + v + " is outside " + min + ".." + max + ", using " + def);
            return def;
        }
        return v;
    }

    public boolean getBoolean(String path, boolean def) {
        if (!section.contains(path)) {
            return def;
        }
        Object value = section.get(path);
        if (value instanceof Boolean b) {
            return b;
        }
        issues.warn(file, full(path), "expected true/false but found '" + value + "', using " + def);
        return def;
    }

    public String getString(String path, String def) {
        if (!section.contains(path)) {
            return def;
        }
        Object value = section.get(path);
        if (value == null || value instanceof ConfigurationSection || value instanceof List<?>) {
            issues.warn(file, full(path), "expected text, using default");
            return def;
        }
        return String.valueOf(value);
    }

    public List<String> getStringList(String path, List<String> def) {
        if (!section.contains(path)) {
            return def;
        }
        if (!section.isList(path)) {
            issues.warn(file, full(path), "expected a list, using default");
            return def;
        }
        List<String> out = new ArrayList<>();
        for (Object o : section.getList(path, List.of())) {
            if (o != null) {
                out.add(String.valueOf(o));
            }
        }
        return out;
    }

    public <E extends Enum<E>> E getEnum(String path, Class<E> type, E def) {
        if (!section.contains(path)) {
            return def;
        }
        String raw = String.valueOf(section.get(path)).trim().toUpperCase(Locale.ROOT).replace('-', '_');
        try {
            return Enum.valueOf(type, raw);
        } catch (IllegalArgumentException ex) {
            issues.warn(file, full(path), "unknown value '" + raw + "', expected one of "
                    + List.of(type.getEnumConstants()) + ", using " + def);
            return def;
        }
    }

    public void warn(String path, String message) {
        issues.warn(file, full(path), message);
    }
}
