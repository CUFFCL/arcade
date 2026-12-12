package com.cuffcl.arcade.arena.setup;

import com.cuffcl.arcade.arena.ArenaFeature;

/**
 * One guided setup step. The three base steps (centre, playable region, spectator spawn) are
 * followed by the game's own features.
 */
public record SetupStep(String key, ArenaFeature.Kind kind, int min, int max, String title, String instruction,
                        Base base) {

    /** Steps backed by first-class arena fields rather than feature maps. */
    public enum Base { CENTER, BOUNDS, SPECTATOR, NONE }

    public static SetupStep of(ArenaFeature feature) {
        return new SetupStep(feature.key(), feature.kind(), feature.minCount(), feature.maxCount(), feature.title(),
                feature.instruction(), Base.NONE);
    }

    public boolean optional() {
        return kind == ArenaFeature.Kind.NUMBER || min == 0;
    }
}
