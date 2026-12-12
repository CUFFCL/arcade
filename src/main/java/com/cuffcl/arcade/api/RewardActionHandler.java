package com.cuffcl.arcade.api;

import java.util.Map;
import java.util.UUID;

/**
 * Runs a Reward Studio custom action for another plugin. Register one with
 * {@link ArcadeApi#registerRewardAction(String, RewardActionHandler)}; staff then pick its id in the
 * Reward Studio. Called on the main thread; return {@code false} when the action could not run, and it is
 * retried the next time the player joins.
 */
@FunctionalInterface
public interface RewardActionHandler {

    /** Everything about the earned reward. {@code test} is true for a test from the Reward Studio. */
    record Context(String action, Map<String, String> params, UUID playerId, String playerName, String gameId, String matchId,
                   int placement, boolean test) { }

    boolean run(Context context);
}
