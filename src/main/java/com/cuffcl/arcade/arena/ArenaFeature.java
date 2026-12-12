package com.cuffcl.arcade.arena;

/**
 * A piece of arena data a game needs, used to drive both the guided setup wizard and the
 * validator.
 *
 * @param key         storage key, e.g. {@code beacons} or {@code tile_red}
 * @param kind        what kind of data is collected
 * @param minCount    minimum entries (0 means optional)
 * @param maxCount    maximum entries
 * @param title       short title shown in the wizard
 * @param instruction what the admin should do
 */
public record ArenaFeature(String key, Kind kind, int minCount, int maxCount, String title, String instruction) {

    public enum Kind {
        /** A single location. */
        POINT,
        /** A list of locations. */
        POINTS,
        /** A list of block regions selected with the wand. */
        REGIONS,
        /** A numeric option. {@code minCount}/{@code maxCount} are the allowed value range. */
        NUMBER
    }

    public static ArenaFeature point(String key, String title, String instruction) {
        return new ArenaFeature(key, Kind.POINT, 1, 1, title, instruction);
    }

    public static ArenaFeature optionalPoint(String key, String title, String instruction) {
        return new ArenaFeature(key, Kind.POINT, 0, 1, title, instruction);
    }

    public static ArenaFeature points(String key, int min, int max, String title, String instruction) {
        return new ArenaFeature(key, Kind.POINTS, min, max, title, instruction);
    }

    public static ArenaFeature regions(String key, int min, int max, String title, String instruction) {
        return new ArenaFeature(key, Kind.REGIONS, min, max, title, instruction);
    }

    public static ArenaFeature number(String key, int min, int max, String title, String instruction) {
        return new ArenaFeature(key, Kind.NUMBER, min, max, title, instruction);
    }

    public boolean required() {
        return kind == Kind.NUMBER ? false : minCount > 0;
    }
}
