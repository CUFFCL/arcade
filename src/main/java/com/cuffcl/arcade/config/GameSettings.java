package com.cuffcl.arcade.config;

import com.cuffcl.arcade.arena.selection.SelectionRules;

/**
 * Per-game configuration from {@code games.yml}. The {@code tuning} object is the parsed,
 * game-specific tuning record produced by the game's definition.
 */
public record GameSettings(
        String gameId,
        boolean enabled,
        double weight,
        int minPlayers,
        int maxPlayers,
        int overtimeAfterSeconds,
        int hardCapSeconds,
        Object tuning,
        SelectionRules.SelectionOverride arenaSelection) {

    public GameSettings withWeight(double newWeight) {
        return new GameSettings(gameId, enabled, newWeight, minPlayers, maxPlayers, overtimeAfterSeconds,
                hardCapSeconds, tuning, arenaSelection);
    }

    public GameSettings withEnabled(boolean newEnabled) {
        return new GameSettings(gameId, newEnabled, weight, minPlayers, maxPlayers, overtimeAfterSeconds,
                hardCapSeconds, tuning, arenaSelection);
    }

    public <T> T tuning(Class<T> type) {
        return type.cast(tuning);
    }
}
