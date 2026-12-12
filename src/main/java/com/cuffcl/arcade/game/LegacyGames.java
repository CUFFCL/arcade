package com.cuffcl.arcade.game;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * Game ids from earlier versions. A renamed game keeps working under its old id everywhere data is read
 * (arenas, configuration, Reward Studio, statistics); a removed game's entries are kept on disk but ignored.
 *
 * <ul>
 *   <li>{@code blast_ball} became {@code balley} (BlastBall was renamed Balley).
 *   <li>{@code sky_sweep} was removed.
 * </ul>
 */
public final class LegacyGames {

    /** Old id to current id. */
    public static final Map<String, String> RENAMED = Map.of("blast_ball", "balley", "blastball", "balley");
    /** Ids of games that no longer exist. */
    public static final Set<String> REMOVED = Set.of("sky_sweep");

    private LegacyGames() {
    }

    /** The current id for an id read from older data (lower case, as {@link GameRegistry#normalize} gives it). */
    public static String current(String normalizedId) {
        return RENAMED.getOrDefault(normalizedId, normalizedId);
    }

    public static boolean removed(String id) {
        return id != null && REMOVED.contains(id.toLowerCase(Locale.ROOT));
    }

    /**
     * Adapts a configuration file as read from disk, in memory only (the file itself is not rewritten):
     * in {@code games.yml} the section of a renamed game becomes the section of its new id unless that one is
     * already there, and sections of removed games are dropped; in {@code messages.yml} the texts of renamed
     * and removed games are dropped, so the current texts are used. Returns one line per change, for the log.
     */
    public static List<String> adapt(String fileName, YamlConfiguration yaml) {
        List<String> notes = new ArrayList<>();
        ConfigurationSection games = yaml.getConfigurationSection("games");
        if (games == null || !(fileName.equals("games.yml") || fileName.equals("messages.yml"))) {
            return notes;
        }
        for (Map.Entry<String, String> rename : RENAMED.entrySet()) {
            String old = "games." + rename.getKey();
            String now = "games." + rename.getValue();
            if (!yaml.isConfigurationSection(old)) {
                continue;
            }
            if (fileName.equals("games.yml") && !yaml.isConfigurationSection(now)) {
                ConfigurationSection from = yaml.getConfigurationSection(old);
                for (String key : from.getKeys(true)) {
                    if (!from.isConfigurationSection(key)) {
                        yaml.set(now + "." + key, from.get(key));
                    }
                }
                notes.add(fileName + ": the settings under " + old + " now apply to " + now);
            } else {
                notes.add(fileName + ": " + old + " is no longer used; the texts under " + now + " apply");
            }
            yaml.set(old, null);
        }
        for (String id : REMOVED) {
            String path = "games." + id;
            if (yaml.isConfigurationSection(path)) {
                yaml.set(path, null);
                notes.add(fileName + ": " + path + " is ignored; that game was removed");
            }
        }
        return notes;
    }
}
