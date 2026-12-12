package com.cuffcl.arcade.arena;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * The arena data a game needs beyond the common centre, bounds and spectator spawn, plus optional
 * game specific consistency checks.
 */
public final class ArenaRequirements {

    private final List<ArenaFeature> features;
    private final List<Function<ArenaDraft, List<String>>> customChecks;

    private ArenaRequirements(List<ArenaFeature> features, List<Function<ArenaDraft, List<String>>> customChecks) {
        this.features = List.copyOf(features);
        this.customChecks = List.copyOf(customChecks);
    }

    public static Builder builder() {
        return new Builder();
    }

    public List<ArenaFeature> features() {
        return features;
    }

    public List<String> runCustomChecks(ArenaDraft draft) {
        List<String> problems = new ArrayList<>();
        for (Function<ArenaDraft, List<String>> check : customChecks) {
            problems.addAll(check.apply(draft));
        }
        return problems;
    }

    public static final class Builder {
        private final List<ArenaFeature> features = new ArrayList<>();
        private final List<Function<ArenaDraft, List<String>>> checks = new ArrayList<>();

        public Builder feature(ArenaFeature feature) {
            features.add(feature);
            return this;
        }

        public Builder spawns(int min, String instruction) {
            return feature(ArenaFeature.points(Arena.SPAWNS, min, 128, "Player spawns", instruction));
        }

        public Builder check(Function<ArenaDraft, List<String>> check) {
            checks.add(check);
            return this;
        }

        public ArenaRequirements build() {
            return new ArenaRequirements(features, checks);
        }
    }
}
