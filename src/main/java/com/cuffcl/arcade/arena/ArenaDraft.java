package com.cuffcl.arcade.arena;

import com.cuffcl.arcade.util.Cuboid;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Mutable arena under construction in the setup wizard. */
public final class ArenaDraft {

    private final String id;
    private final String gameId;
    private String worldName;
    private boolean enabled;
    private ArenaPoint center;
    private Cuboid bounds;
    private ArenaPoint spectator;
    private final Map<String, List<ArenaPoint>> points = new LinkedHashMap<>();
    private final Map<String, List<Cuboid>> regions = new LinkedHashMap<>();
    private final Map<String, Double> options = new LinkedHashMap<>();
    private ArenaProfile profile = ArenaProfile.unsized();

    public ArenaDraft(String id, String gameId) {
        this.id = id;
        this.gameId = gameId;
    }

    public static ArenaDraft from(Arena arena) {
        ArenaDraft d = new ArenaDraft(arena.id(), arena.gameId());
        d.worldName = arena.worldName();
        d.enabled = arena.enabled();
        d.center = arena.center();
        d.bounds = arena.bounds();
        d.spectator = arena.spectator();
        arena.points().forEach((k, v) -> d.points.put(k, new ArrayList<>(v)));
        arena.regions().forEach((k, v) -> d.regions.put(k, new ArrayList<>(v)));
        d.options.putAll(arena.options());
        d.profile = arena.profile();
        return d;
    }

    /** Copies this draft under a new id, translating every coordinate by the given offset. */
    public ArenaDraft cloneTranslated(String newId, int dx, int dy, int dz, String newWorld) {
        ArenaDraft d = new ArenaDraft(newId, gameId);
        d.worldName = newWorld == null ? worldName : newWorld;
        d.enabled = false;
        d.center = center == null ? null : center.translate(dx, dy, dz);
        d.bounds = bounds == null ? null : bounds.translate(dx, dy, dz);
        d.spectator = spectator == null ? null : spectator.translate(dx, dy, dz);
        points.forEach((k, v) -> d.points.put(k, new ArrayList<>(v.stream().map(p -> p.translate(dx, dy, dz)).toList())));
        regions.forEach((k, v) -> d.regions.put(k, new ArrayList<>(v.stream().map(c -> c.translate(dx, dy, dz)).toList())));
        d.options.putAll(options);
        d.profile = profile;
        return d;
    }

    public ArenaProfile profile() {
        return profile;
    }

    public void profile(ArenaProfile profile) {
        this.profile = profile;
    }

    public String id() {
        return id;
    }

    public String gameId() {
        return gameId;
    }

    public String worldName() {
        return worldName;
    }

    public void worldName(String worldName) {
        this.worldName = worldName;
    }

    public boolean enabled() {
        return enabled;
    }

    public void enabled(boolean enabled) {
        this.enabled = enabled;
    }

    public ArenaPoint center() {
        return center;
    }

    public void center(ArenaPoint center) {
        this.center = center;
    }

    public Cuboid bounds() {
        return bounds;
    }

    public void bounds(Cuboid bounds) {
        this.bounds = bounds;
    }

    public ArenaPoint spectator() {
        return spectator;
    }

    public void spectator(ArenaPoint spectator) {
        this.spectator = spectator;
    }

    public List<ArenaPoint> points(String key) {
        return points.computeIfAbsent(key, k -> new ArrayList<>());
    }

    public List<Cuboid> regions(String key) {
        return regions.computeIfAbsent(key, k -> new ArrayList<>());
    }

    public Map<String, Double> options() {
        return options;
    }

    public Map<String, List<ArenaPoint>> allPoints() {
        return points;
    }

    public Map<String, List<Cuboid>> allRegions() {
        return regions;
    }

    /** Builds an immutable arena or reports which base field is missing. */
    public Optional<Arena> build() {
        if (worldName == null || center == null || bounds == null || spectator == null) {
            return Optional.empty();
        }
        Map<String, List<ArenaPoint>> p = new LinkedHashMap<>();
        points.forEach((k, v) -> {
            if (!v.isEmpty()) {
                p.put(k, v);
            }
        });
        Map<String, List<Cuboid>> r = new LinkedHashMap<>();
        regions.forEach((k, v) -> {
            if (!v.isEmpty()) {
                r.put(k, v);
            }
        });
        return Optional.of(new Arena(id, gameId, worldName, enabled, center, bounds, spectator, p, r, options, profile));
    }
}
