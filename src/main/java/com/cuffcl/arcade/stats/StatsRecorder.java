package com.cuffcl.arcade.stats;

import com.cuffcl.arcade.storage.ProfileData;

/** Pure statistic updates applied when a match ends. */
public final class StatsRecorder {

    private StatsRecorder() {
    }

    /** Records a completed match for a player with the given 1-based placement. */
    public static void recordPlacement(ProfileData data, String gameId, int placement) {
        data.gamesPlayed++;
        ProfileData.GameStat stat = data.game(gameId);
        stat.played++;
        if (placement == 1) {
            data.wins++;
            stat.wins++;
        }
        if (placement >= 1 && placement <= 3) {
            data.top3++;
            stat.top3++;
        }
        if (placement >= 1 && (stat.bestPlacement == 0 || placement < stat.bestPlacement)) {
            stat.bestPlacement = placement;
        }
    }

    /** Records a match the player left early: counts as played, never as a placement. */
    public static void recordLeave(ProfileData data, String gameId) {
        data.gamesPlayed++;
        data.game(gameId).played++;
    }
}
