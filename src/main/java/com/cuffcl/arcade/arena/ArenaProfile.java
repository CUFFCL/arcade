package com.cuffcl.arcade.arena;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/**
 * What the automatic arena selection knows about an arena. A player count of 0 means "not set on
 * this arena": the value then comes from the size range of the arena's game.
 *
 * @param displayName        name shown to players, or null to use a prettified id
 * @param size               size category
 * @param minPlayers         fewest players this arena is meant for, 0 to inherit
 * @param maxPlayers         most players this arena can hold, 0 to inherit; never exceeded
 * @param recommendedPlayers player count it plays best at, 0 for no preference
 * @param weight             relative chance among equally suitable arenas, above 0
 * @param tags               free labels for staff, lower case
 * @param setupVersion       version of the arena format this arena was saved in
 */
public record ArenaProfile(String displayName, ArenaSize size, int minPlayers, int maxPlayers, int recommendedPlayers,
                           double weight, Set<String> tags, int setupVersion) {

    /** The arena format written by this build. Arenas without a version are from before the size system. */
    public static final int CURRENT_VERSION = 2;
    /** Most players any one arena may be configured for. */
    public static final int MAX_CAPACITY = 500;

    public ArenaProfile {
        tags = tags == null ? Set.of() : Set.copyOf(tags);
    }

    /** An arena that has not been sized: every player count its game allows, no preference. */
    public static ArenaProfile unsized() {
        return new ArenaProfile(null, ArenaSize.ANY, 0, 0, 0, 1.0, Set.of(), CURRENT_VERSION);
    }

    public ArenaProfile withDisplayName(String value) {
        return new ArenaProfile(value, size, minPlayers, maxPlayers, recommendedPlayers, weight, tags, setupVersion);
    }

    public ArenaProfile withSize(ArenaSize value) {
        return new ArenaProfile(displayName, value, minPlayers, maxPlayers, recommendedPlayers, weight, tags, setupVersion);
    }

    public ArenaProfile withCapacity(int min, int max) {
        return new ArenaProfile(displayName, size, min, max, recommendedPlayers, weight, tags, setupVersion);
    }

    public ArenaProfile withRecommended(int value) {
        return new ArenaProfile(displayName, size, minPlayers, maxPlayers, value, weight, tags, setupVersion);
    }

    public ArenaProfile withWeight(double value) {
        return new ArenaProfile(displayName, size, minPlayers, maxPlayers, recommendedPlayers, value, tags, setupVersion);
    }

    public ArenaProfile withTag(String tag, boolean present) {
        Set<String> next = new TreeSet<>(tags);
        String clean = tag.trim().toLowerCase(Locale.ROOT);
        if (present) {
            next.add(clean);
        } else {
            next.remove(clean);
        }
        return new ArenaProfile(displayName, size, minPlayers, maxPlayers, recommendedPlayers, weight, next, setupVersion);
    }

    /** Problems with these values on their own, for validation. */
    public List<String> problems() {
        List<String> out = new ArrayList<>();
        if (minPlayers < 0 || maxPlayers < 0 || recommendedPlayers < 0) {
            out.add("player counts cannot be negative");
        }
        if (maxPlayers > MAX_CAPACITY) {
            out.add("max-players " + maxPlayers + " is above the limit of " + MAX_CAPACITY);
        }
        if (minPlayers > 0 && maxPlayers > 0 && minPlayers > maxPlayers) {
            out.add("min-players " + minPlayers + " is above max-players " + maxPlayers);
        }
        if (recommendedPlayers > 0 && maxPlayers > 0 && recommendedPlayers > maxPlayers) {
            out.add("recommended-players " + recommendedPlayers + " is above max-players " + maxPlayers);
        }
        if (recommendedPlayers > 0 && minPlayers > 0 && recommendedPlayers < minPlayers) {
            out.add("recommended-players " + recommendedPlayers + " is below min-players " + minPlayers);
        }
        if (!(weight > 0) || Double.isInfinite(weight)) {
            out.add("weight must be above 0");
        }
        return out;
    }
}
