package com.cuffcl.arcade.arena;

import java.util.Locale;
import java.util.Optional;

/**
 * Size category of an arena. {@link #ANY} is how arenas from before the size system load: it says
 * nothing about the size, so such an arena keeps taking every player count its game allows and is
 * never treated as a better match than an arena that was sized on purpose.
 */
public enum ArenaSize {
    SMALL, MEDIUM, LARGE, ANY;

    public static Optional<ArenaSize> parse(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(valueOf(raw.trim().toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    /** How far apart two sizes are on the small to large scale; {@code ANY} sits one step from everything. */
    public int distanceTo(ArenaSize other) {
        if (this == ANY || other == ANY) {
            return 1;
        }
        return Math.abs(ordinal() - other.ordinal());
    }
}
