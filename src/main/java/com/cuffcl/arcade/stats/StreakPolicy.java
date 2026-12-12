package com.cuffcl.arcade.stats;

import com.cuffcl.arcade.config.RewardSettings;
import com.cuffcl.arcade.storage.ProfileData;

/** Pure event streak rules. */
public final class StreakPolicy {

    /**
     * Outcome of completing an event.
     *
     * @param streak       streak value after this event
     * @param bonusPercent battle pass XP bonus for this event
     * @param mystery      whether the mystery reward is earned by this event
     */
    public record Result(int streak, int bonusPercent, boolean mystery) { }

    private StreakPolicy() {
    }

    /** The streak value a player effectively has right now (expired streaks read as zero). */
    public static int current(ProfileData data, long nowMillis, RewardSettings.Streak settings) {
        if (!settings.enabled()) {
            return 0;
        }
        long expiry = settings.expireHours() * 3_600_000L;
        if (data.lastEventMillis > 0 && nowMillis - data.lastEventMillis > expiry) {
            return 0;
        }
        return data.streak;
    }

    /** Advances the streak for a completed event and mutates {@code data}. */
    public static Result complete(ProfileData data, long nowMillis, RewardSettings.Streak settings) {
        if (!settings.enabled()) {
            data.lastEventMillis = nowMillis;
            return new Result(0, 0, false);
        }
        int next = current(data, nowMillis, settings) + 1;
        boolean mystery = settings.mysteryAt() > 0 && next >= settings.mysteryAt();
        int bonus = settings.bonusFor(next);
        if (mystery && settings.afterMystery() == RewardSettings.AfterMystery.RESET) {
            data.streak = 0;
        } else {
            data.streak = next;
        }
        data.lastEventMillis = nowMillis;
        return new Result(next, bonus, mystery);
    }

    /** A player who left a match early loses their streak. */
    public static void breakStreak(ProfileData data) {
        data.streak = 0;
    }
}
