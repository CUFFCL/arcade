package com.cuffcl.arcade.stats;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.cinematic.CinematicPreference;
import com.cuffcl.arcade.config.RewardSettings;
import com.cuffcl.arcade.fx.EffectsProfile;
import com.cuffcl.arcade.storage.ProfileData;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StreakAndStatsTest {

    private static final RewardSettings.Streak STREAK = new RewardSettings.Streak(true, 24, Map.of(1, 5, 2, 10, 3, 15), 4,
            RewardSettings.Bundle.EMPTY, List.of(), RewardSettings.AfterMystery.RESET);

    private static ProfileData profile() {
        return new ProfileData(UUID.randomUUID(), "Steve", CinematicPreference.FIRST, EffectsProfile.NORMAL);
    }

    @Test
    void streakGrowsGivesBonusesAndResetsAfterMystery() {
        ProfileData p = profile();
        long now = 1_000_000;
        assertEquals(5, StreakPolicy.complete(p, now, STREAK).bonusPercent());
        assertEquals(10, StreakPolicy.complete(p, now + 1000, STREAK).bonusPercent());
        assertEquals(15, StreakPolicy.complete(p, now + 2000, STREAK).bonusPercent());
        StreakPolicy.Result fourth = StreakPolicy.complete(p, now + 3000, STREAK);
        assertTrue(fourth.mystery());
        assertEquals(4, fourth.streak());
        assertEquals(0, p.streak, "configured to reset after the mystery reward");
    }

    @Test
    void streakExpires() {
        ProfileData p = profile();
        StreakPolicy.complete(p, 0, STREAK);
        StreakPolicy.complete(p, 1000, STREAK);
        assertEquals(2, StreakPolicy.current(p, 2000, STREAK));
        assertEquals(0, StreakPolicy.current(p, 1000 + 25 * 3_600_000L, STREAK));
        assertEquals(1, StreakPolicy.complete(p, 1000 + 25 * 3_600_000L, STREAK).streak());
    }

    @Test
    void holdModeKeepsTopTier() {
        RewardSettings.Streak hold = new RewardSettings.Streak(true, 24, Map.of(1, 5), 2, RewardSettings.Bundle.EMPTY,
                List.of(), RewardSettings.AfterMystery.HOLD);
        ProfileData p = profile();
        StreakPolicy.complete(p, 0, hold);
        assertTrue(StreakPolicy.complete(p, 1, hold).mystery());
        assertEquals(2, p.streak);
    }

    @Test
    void leavingBreaksStreak() {
        ProfileData p = profile();
        StreakPolicy.complete(p, 0, STREAK);
        StreakPolicy.breakStreak(p);
        assertEquals(0, p.streak);
    }

    @Test
    void statsRecordPlacements() {
        ProfileData p = profile();
        StatsRecorder.recordPlacement(p, "hexfall", 1);
        StatsRecorder.recordPlacement(p, "hexfall", 3);
        StatsRecorder.recordPlacement(p, "hexfall", 7);
        StatsRecorder.recordLeave(p, "hexfall");
        assertEquals(4, p.gamesPlayed);
        assertEquals(1, p.wins);
        assertEquals(2, p.top3);
        ProfileData.GameStat stat = p.game("hexfall");
        assertEquals(4, stat.played);
        assertEquals(1, stat.bestPlacement);
        assertFalse(p.games.containsKey("simon_says"));
    }
}
