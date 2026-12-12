package com.cuffcl.arcade.arena.setup;

import com.cuffcl.arcade.arena.ArenaDraft;
import com.cuffcl.arcade.arena.ArenaFeature;
import com.cuffcl.arcade.arena.ArenaValidator;
import com.cuffcl.arcade.arena.ArenaPoint;
import com.cuffcl.arcade.game.GameDefinition;
import com.cuffcl.arcade.util.Cuboid;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.bukkit.Location;

/** A staff member's in-progress arena setup. */
public final class SetupSession {

    private final UUID admin;
    private final GameDefinition game;
    private final ArenaDraft draft;
    private final List<SetupStep> steps;
    private final boolean editing;
    private int index;
    private Location pos1;
    private Location pos2;

    public SetupSession(UUID admin, GameDefinition game, ArenaDraft draft, boolean editing) {
        this.admin = admin;
        this.game = game;
        this.draft = draft;
        this.editing = editing;
        this.steps = buildSteps(game);
    }

    static List<SetupStep> buildSteps(GameDefinition game) {
        List<SetupStep> steps = new ArrayList<>();
        steps.add(new SetupStep("center", ArenaFeature.Kind.POINT, 1, 1, "Arena center",
                "Stand at the arena center and press SET LOCATION.", SetupStep.Base.CENTER));
        steps.add(new SetupStep("bounds", ArenaFeature.Kind.REGIONS, 1, 1, "Playable region",
                "Left-click Corner 1 and right-click the opposite Corner 2 with the selection wand (or use "
                        + "/minigame setup pos1 and pos2), then press SAVE SELECTION.",
                SetupStep.Base.BOUNDS));
        steps.add(new SetupStep("spectator", ArenaFeature.Kind.POINT, 1, 1, "Spectator spawn",
                "Stand where eliminated players should watch from and press SET LOCATION.", SetupStep.Base.SPECTATOR));
        for (ArenaFeature feature : game.requirements().features()) {
            steps.add(SetupStep.of(feature));
        }
        return steps;
    }

    public UUID admin() {
        return admin;
    }

    public GameDefinition game() {
        return game;
    }

    public ArenaDraft draft() {
        return draft;
    }

    public boolean editing() {
        return editing;
    }

    public List<SetupStep> steps() {
        return steps;
    }

    public SetupStep current() {
        return steps.get(index);
    }

    public int index() {
        return index;
    }

    public boolean isLast() {
        return index >= steps.size() - 1;
    }

    public boolean next() {
        if (index < steps.size() - 1) {
            index++;
            return true;
        }
        return false;
    }

    public boolean back() {
        if (index > 0) {
            index--;
            return true;
        }
        return false;
    }

    public void jump(int step) {
        index = Math.max(0, Math.min(steps.size() - 1, step));
    }

    public Location pos1() {
        return pos1;
    }

    public Location pos2() {
        return pos2;
    }

    public void pos1(Location loc) {
        this.pos1 = loc == null ? null : loc.clone();
    }

    public void pos2(Location loc) {
        this.pos2 = loc == null ? null : loc.clone();
    }

    public void clearSelection() {
        pos1 = null;
        pos2 = null;
    }

    /** The wand selection as a region, or null when incomplete or across worlds. */
    public Cuboid selection() {
        if (pos1 == null || pos2 == null || !pos1.getWorld().equals(pos2.getWorld())) {
            return null;
        }
        return Cuboid.of(pos1.getBlockX(), pos1.getBlockY(), pos1.getBlockZ(), pos2.getBlockX(), pos2.getBlockY(),
                pos2.getBlockZ());
    }

    /** Number of values recorded for a step. */
    public int count(SetupStep step) {
        return switch (step.base()) {
            case CENTER -> draft.center() == null ? 0 : 1;
            case BOUNDS -> draft.bounds() == null ? 0 : 1;
            case SPECTATOR -> draft.spectator() == null ? 0 : 1;
            case NONE -> switch (step.kind()) {
                case POINT, POINTS -> draft.allPoints().getOrDefault(step.key(), List.of()).size();
                case REGIONS -> draft.allRegions().getOrDefault(step.key(), List.of()).size();
                case NUMBER -> draft.options().containsKey(step.key()) ? 1 : 0;
            };
        };
    }

    public boolean satisfied(SetupStep step) {
        return step.optional() || count(step) >= step.min();
    }

    /** Records a point for the current step; returns a short result key. */
    public String setPoint(Location location) {
        SetupStep step = current();
        ArenaPoint point = ArenaPoint.of(location);
        switch (step.base()) {
            case CENTER -> {
                draft.center(ArenaPoint.centered(location));
                draft.worldName(location.getWorld().getName());
                return "set";
            }
            case SPECTATOR -> {
                if (otherWorld(location)) {
                    return "other-world";
                }
                Cuboid bounds = draft.bounds();
                if (bounds != null && !bounds.expand(ArenaValidator.SPECTATOR_MARGIN)
                        .contains(point.x(), point.y(), point.z())) {
                    return "spectator-far";
                }
                draft.spectator(point);
                return "set";
            }
            case BOUNDS -> {
                return "wrong-kind";
            }
            case NONE -> {
                if (otherWorld(location)) {
                    return "other-world";
                }
                if (step.kind() == ArenaFeature.Kind.POINT) {
                    List<ArenaPoint> list = draft.points(step.key());
                    list.clear();
                    list.add(point);
                    return "set";
                }
                if (step.kind() == ArenaFeature.Kind.POINTS) {
                    List<ArenaPoint> list = draft.points(step.key());
                    if (list.size() >= step.max()) {
                        return "full";
                    }
                    list.add(point);
                    return "added";
                }
                return "wrong-kind";
            }
            default -> throw new IllegalStateException();
        }
    }

    private boolean otherWorld(Location location) {
        return draft.worldName() != null && !draft.worldName().equals(location.getWorld().getName());
    }

    /**
     * Saves the wand selection for the current region step. Nothing is recorded unless both
     * corners are set in the arena's world and the region is a valid size; a saved selection is
     * cleared so the next region starts fresh.
     */
    public String saveSelection() {
        SetupStep step = current();
        if (step.kind() != ArenaFeature.Kind.REGIONS) {
            return "wrong-kind";
        }
        if (pos1 == null && pos2 == null) {
            return "no-selection";
        }
        if (pos1 == null) {
            return "missing-corner1";
        }
        if (pos2 == null) {
            return "missing-corner2";
        }
        Cuboid selection = selection();
        if (selection == null) {
            return "different-worlds";
        }
        if (draft.worldName() != null && !draft.worldName().equals(pos1.getWorld().getName())) {
            return "other-world";
        }
        if (step.base() == SetupStep.Base.BOUNDS) {
            if (selection.sizeX() > ArenaValidator.MAX_HORIZONTAL_SIZE || selection.sizeZ() > ArenaValidator.MAX_HORIZONTAL_SIZE
                    || selection.sizeY() > ArenaValidator.MAX_VERTICAL_SIZE) {
                return "too-large";
            }
            if (selection.sizeX() < 5 || selection.sizeZ() < 5 || selection.sizeY() < 3) {
                return "too-small";
            }
            draft.bounds(selection);
            if (draft.worldName() == null) {
                draft.worldName(pos1.getWorld().getName());
            }
            clearSelection();
            return "set";
        }
        Cuboid bounds = draft.bounds();
        if (bounds != null && !bounds.containsCuboid(selection)) {
            return "outside-bounds";
        }
        List<Cuboid> list = draft.regions(step.key());
        if (list.size() >= step.max()) {
            return "full";
        }
        list.add(selection);
        clearSelection();
        return "added";
    }

    public String setNumber(double value) {
        SetupStep step = current();
        if (step.kind() != ArenaFeature.Kind.NUMBER) {
            return "wrong-kind";
        }
        if (!Double.isFinite(value) || value < step.min() || value > step.max()) {
            return "out-of-range";
        }
        draft.options().put(step.key(), value);
        return "set";
    }

    public void undo() {
        SetupStep step = current();
        switch (step.base()) {
            case CENTER -> draft.center(null);
            case BOUNDS -> draft.bounds(null);
            case SPECTATOR -> draft.spectator(null);
            case NONE -> {
                switch (step.kind()) {
                    case POINT, POINTS -> {
                        List<ArenaPoint> list = draft.points(step.key());
                        if (!list.isEmpty()) {
                            list.remove(list.size() - 1);
                        }
                    }
                    case REGIONS -> {
                        List<Cuboid> list = draft.regions(step.key());
                        if (!list.isEmpty()) {
                            list.remove(list.size() - 1);
                        }
                    }
                    case NUMBER -> draft.options().remove(step.key());
                    default -> throw new IllegalStateException();
                }
            }
            default -> throw new IllegalStateException();
        }
    }

    public void clearStep() {
        SetupStep step = current();
        if (step.base() != SetupStep.Base.NONE) {
            undo();
            return;
        }
        switch (step.kind()) {
            case POINT, POINTS -> draft.points(step.key()).clear();
            case REGIONS -> draft.regions(step.key()).clear();
            case NUMBER -> draft.options().remove(step.key());
            default -> throw new IllegalStateException();
        }
    }
}
