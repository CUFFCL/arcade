package com.cuffcl.arcade.arena;

import com.cuffcl.arcade.util.Cuboid;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;

/**
 * Validates arenas and explains exactly what is missing. Structural checks are pure; world
 * checks only inspect chunks that are already loaded so validation never forces chunk loads.
 */
public final class ArenaValidator {

    /** Largest horizontal arena edge, keeps block restoration and scans bounded. */
    public static final int MAX_HORIZONTAL_SIZE = 256;
    /** Largest arena height. */
    public static final int MAX_VERTICAL_SIZE = 128;
    /** Spectator spawn may be this far outside the playable bounds. */
    public static final int SPECTATOR_MARGIN = 48;

    private ArenaValidator() {
    }

    public static ValidationReport validateStructure(ArenaDraft draft, ArenaRequirements requirements) {
        ValidationReport report = new ValidationReport(draft.id());
        report.check(draft.worldName() != null, "world selected", "set the centre to record the arena world");
        Cuboid bounds = draft.bounds();
        if (bounds == null) {
            report.fail("playable region configured", "select two corners with the wand and save the bounds step");
        } else if (bounds.sizeX() > MAX_HORIZONTAL_SIZE || bounds.sizeZ() > MAX_HORIZONTAL_SIZE
                || bounds.sizeY() > MAX_VERTICAL_SIZE) {
            report.fail("playable region configured", "region " + bounds.sizeX() + "x" + bounds.sizeY() + "x"
                    + bounds.sizeZ() + " exceeds the maximum " + MAX_HORIZONTAL_SIZE + "x" + MAX_VERTICAL_SIZE
                    + "x" + MAX_HORIZONTAL_SIZE);
        } else if (bounds.sizeX() < 5 || bounds.sizeZ() < 5 || bounds.sizeY() < 3) {
            report.fail("playable region configured", "region is too small (minimum 5x3x5)");
        } else {
            report.ok("playable region configured");
        }

        ArenaPoint center = draft.center();
        if (center == null) {
            report.fail("center configured", "stand at the arena centre and set the centre step");
        } else if (bounds != null && !bounds.contains(center.x(), center.y(), center.z())) {
            report.fail("center configured", "centre " + center.describe() + " is outside the playable region");
        } else {
            report.ok("center configured");
        }

        ArenaPoint spectator = draft.spectator();
        if (spectator == null) {
            report.fail("spectator spawn configured", "stand where spectators should appear and set the spectator step");
        } else if (bounds != null && !bounds.expand(SPECTATOR_MARGIN).contains(spectator.x(), spectator.y(), spectator.z())) {
            report.fail("spectator spawn configured", "spectator spawn is more than " + SPECTATOR_MARGIN
                    + " blocks away from the playable region");
        } else {
            report.ok("spectator spawn configured");
        }

        boolean allFeaturesOk = true;
        for (ArenaFeature feature : requirements.features()) {
            String problem = checkFeature(draft, feature, bounds);
            if (problem != null) {
                allFeaturesOk = false;
                report.fail(feature.title(), problem);
            }
        }
        List<String> custom = requirements.runCustomChecks(draft);
        for (String problem : custom) {
            allFeaturesOk = false;
            report.fail("game specific data", problem);
        }
        if (allFeaturesOk) {
            report.ok("required game points configured");
        }
        return report;
    }

    private static String checkFeature(ArenaDraft draft, ArenaFeature feature, Cuboid bounds) {
        switch (feature.kind()) {
            case POINT, POINTS -> {
                List<ArenaPoint> list = draft.allPoints().getOrDefault(feature.key(), List.of());
                if (list.size() < feature.minCount()) {
                    return "needs at least " + feature.minCount() + " point(s), has " + list.size() + " - "
                            + feature.instruction();
                }
                if (list.size() > feature.maxCount()) {
                    return "allows at most " + feature.maxCount() + " point(s), has " + list.size();
                }
                if (bounds != null) {
                    for (int i = 0; i < list.size(); i++) {
                        ArenaPoint p = list.get(i);
                        if (!bounds.contains(p.x(), p.y(), p.z())) {
                            return "point #" + (i + 1) + " at " + p.describe() + " is outside the playable region";
                        }
                    }
                }
                return null;
            }
            case REGIONS -> {
                List<Cuboid> list = draft.allRegions().getOrDefault(feature.key(), List.of());
                if (list.size() < feature.minCount()) {
                    return "needs at least " + feature.minCount() + " region(s), has " + list.size() + " - "
                            + feature.instruction();
                }
                if (list.size() > feature.maxCount()) {
                    return "allows at most " + feature.maxCount() + " region(s), has " + list.size();
                }
                if (bounds != null) {
                    for (int i = 0; i < list.size(); i++) {
                        if (!bounds.containsCuboid(list.get(i))) {
                            return "region #" + (i + 1) + " " + list.get(i).describe() + " is not fully inside the playable region";
                        }
                    }
                }
                return null;
            }
            case NUMBER -> {
                Double value = draft.options().get(feature.key());
                if (value != null && (value < feature.minCount() || value > feature.maxCount())) {
                    return "value " + value + " must be between " + feature.minCount() + " and " + feature.maxCount();
                }
                return null;
            }
            default -> throw new IllegalStateException("Unhandled feature kind " + feature.kind());
        }
    }

    /** Adds world level checks: world loaded and spawn points standing on solid ground. */
    public static void validateWorld(ArenaDraft draft, World world, ValidationReport report) {
        if (world == null) {
            report.fail("world loaded", "world '" + draft.worldName() + "' is not loaded");
            return;
        }
        report.ok("world loaded");
        int unsafe = 0;
        int skipped = 0;
        List<ArenaPoint> spawns = draft.allPoints().getOrDefault(Arena.SPAWNS, List.of());
        List<ArenaPoint> toCheck = new ArrayList<>(spawns);
        if (draft.center() != null) {
            toCheck.add(draft.center());
        }
        for (ArenaPoint p : toCheck) {
            int bx = Cuboid.floor(p.x());
            int by = Cuboid.floor(p.y());
            int bz = Cuboid.floor(p.z());
            if (!world.isChunkLoaded(bx >> 4, bz >> 4)) {
                skipped++;
                continue;
            }
            Block feet = world.getBlockAt(bx, by, bz);
            Block below = world.getBlockAt(bx, by - 1, bz);
            Block head = world.getBlockAt(bx, by + 1, bz);
            boolean ground = below.getType().isSolid() || feet.getType().isSolid() && !feet.getType().isOccluding();
            if (!ground || feet.getType().isOccluding() || head.getType().isOccluding() || isHazard(below.getType())) {
                unsafe++;
            }
        }
        if (unsafe > 0) {
            report.fail("no invalid locations detected", unsafe + " spawn/centre point(s) are not standing on safe solid ground");
        } else if (skipped > 0) {
            report.warn("no invalid locations detected", skipped + " point(s) are in unloaded chunks and were not checked");
        } else {
            report.ok("no invalid locations detected");
        }
    }

    private static boolean isHazard(Material material) {
        return material == Material.LAVA || material == Material.MAGMA_BLOCK || material == Material.FIRE
                || material == Material.CACTUS || material == Material.CAMPFIRE || material == Material.SOUL_CAMPFIRE;
    }
}
