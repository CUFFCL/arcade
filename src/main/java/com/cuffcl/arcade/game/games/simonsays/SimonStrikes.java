package com.cuffcl.arcade.game.games.simonsays;

import com.cuffcl.arcade.game.games.simonsays.challenge.SimonPhase;

/** Pure strike rules: how many mistakes are allowed and when Simon is merciful. */
public final class SimonStrikes {

    private SimonStrikes() {
    }

    /** Strikes that eliminate a player in the given phase (the final round is always sudden death). */
    public static int allowed(SimonPhase phase, SimonTuning tuning) {
        if (phase == SimonPhase.FINAL) {
            return 1;
        }
        return phase.level() >= tuning.latePhase() ? tuning.strikesLate() : tuning.strikesEarly();
    }

    public static boolean eliminates(int strikesAfterMistake, SimonPhase phase, SimonTuning tuning) {
        return strikesAfterMistake >= allowed(phase, tuning);
    }

    /**
     * When every judged player failed the same command (outside the final round) nobody is
     * punished, so a single impossible-feeling command cannot wipe out the whole lobby.
     */
    public static boolean mercy(int failures, int judged, SimonPhase phase, SimonTuning tuning) {
        return tuning.mercyWhenEveryoneFails() && judged > 1 && failures == judged && phase != SimonPhase.FINAL;
    }
}
