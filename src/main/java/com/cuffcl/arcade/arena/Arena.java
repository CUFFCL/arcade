package com.cuffcl.arcade.arena;

import com.cuffcl.arcade.util.Cuboid;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.World;

/**
 * Immutable arena definition. Maps are built manually; the arena only stores the positions,
 * regions and options the plugin needs to run a game on them.
 */
public record Arena(
        String id,
        String gameId,
        String worldName,
        boolean enabled,
        ArenaPoint center,
        Cuboid bounds,
        ArenaPoint spectator,
        Map<String, List<ArenaPoint>> points,
        Map<String, List<Cuboid>> regions,
        Map<String, Double> options,
        ArenaProfile profile) {

    public static final String SPAWNS = "spawns";

    public Arena {
        points = immutableLists(points);
        regions = immutableLists(regions);
        options = Map.copyOf(options);
        profile = profile == null ? ArenaProfile.unsized() : profile;
    }

    /** An arena with no size or capacity of its own. */
    public Arena(String id, String gameId, String worldName, boolean enabled, ArenaPoint center, Cuboid bounds,
                 ArenaPoint spectator, Map<String, List<ArenaPoint>> points, Map<String, List<Cuboid>> regions,
                 Map<String, Double> options) {
        this(id, gameId, worldName, enabled, center, bounds, spectator, points, regions, options, ArenaProfile.unsized());
    }

    private static <T> Map<String, List<T>> immutableLists(Map<String, List<T>> in) {
        Map<String, List<T>> out = new LinkedHashMap<>();
        in.forEach((k, v) -> out.put(k, List.copyOf(v)));
        return Collections.unmodifiableMap(out);
    }

    public World world() {
        return Bukkit.getWorld(worldName);
    }

    public List<ArenaPoint> points(String key) {
        return points.getOrDefault(key, List.of());
    }

    public ArenaPoint point(String key) {
        List<ArenaPoint> list = points(key);
        return list.isEmpty() ? null : list.get(0);
    }

    public List<Cuboid> regions(String key) {
        return regions.getOrDefault(key, List.of());
    }

    public double option(String key, double def) {
        return options.getOrDefault(key, def);
    }

    public List<ArenaPoint> spawns() {
        return points(SPAWNS);
    }

    /** Y level below which a player counts as having fallen out of the arena. */
    public double voidLevel() {
        return bounds.minY() - 1;
    }

    /** Largest radius around the centre that still fits inside the bounds horizontally. */
    public double innerRadius() {
        double dx = Math.min(center.x() - bounds.minX(), bounds.maxX() + 1 - center.x());
        double dz = Math.min(center.z() - bounds.minZ(), bounds.maxZ() + 1 - center.z());
        return Math.max(1.0, Math.min(dx, dz));
    }

    public Arena withEnabled(boolean value) {
        return new Arena(id, gameId, worldName, value, center, bounds, spectator, points, regions, options, profile);
    }

    public Arena withProfile(ArenaProfile value) {
        return new Arena(id, gameId, worldName, enabled, center, bounds, spectator, points, regions, options, value);
    }

    /** The name shown to players: the configured one, else the id with words capitalised. */
    public String displayName() {
        if (profile.displayName() != null && !profile.displayName().isBlank()) {
            return profile.displayName();
        }
        StringBuilder out = new StringBuilder();
        for (String word : id.split("[_\\-]")) {
            if (word.isEmpty()) {
                continue;
            }
            if (out.length() > 0) {
                out.append(' ');
            }
            out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return out.toString();
    }

    /** True if the two arenas share any block in the same world: they cannot run at the same time. */
    public boolean overlaps(Arena other) {
        Cuboid a = bounds;
        Cuboid b = other.bounds;
        return worldName.equals(other.worldName) && a.minX() <= b.maxX() && b.minX() <= a.maxX()
                && a.minY() <= b.maxY() && b.minY() <= a.maxY() && a.minZ() <= b.maxZ() && b.minZ() <= a.maxZ();
    }

    public ArenaDraft toDraft() {
        return ArenaDraft.from(this);
    }
}
