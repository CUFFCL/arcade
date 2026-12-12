package com.cuffcl.arcade.api;

import com.cuffcl.arcade.storage.ProfileData;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Immutable snapshot of a player's arcade statistics. */
public record PlayerStatsView(UUID playerId, String name, int gamesPlayed, int wins, int top3, int streak, long tokens,
                              Map<String, GameStatView> games) {

    /** Per-game statistics. */
    public record GameStatView(int played, int wins, int top3, int bestPlacement) { }

    public PlayerStatsView {
        games = Map.copyOf(games);
    }

    public static PlayerStatsView of(ProfileData data) {
        Map<String, GameStatView> games = new HashMap<>();
        data.games.forEach((k, v) -> games.put(k, new GameStatView(v.played, v.wins, v.top3, v.bestPlacement)));
        return new PlayerStatsView(data.id(), data.name, data.gamesPlayed, data.wins, data.top3, data.streak,
                data.tokens, games);
    }
}
