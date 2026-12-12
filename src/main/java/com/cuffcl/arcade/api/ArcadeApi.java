package com.cuffcl.arcade.api;

import com.cuffcl.arcade.game.GameDefinition;
import com.cuffcl.arcade.integration.PlayerStateIntegration;
import com.cuffcl.arcade.reward.BattlePassRewardProvider;
import com.cuffcl.arcade.reward.CosmeticRewardProvider;
import com.cuffcl.arcade.reward.EconomyRewardProvider;
import com.cuffcl.arcade.reward.TokenRewardProvider;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Public API for other plugins. Obtain it with
 * {@code Bukkit.getServicesManager().load(ArcadeApi.class)}. All methods must be called on the
 * server thread unless they return a future. Lifecycle events live in
 * {@code com.cuffcl.arcade.api.event}.
 */
public interface ArcadeApi {

    /** The event currently accepting players, if any. */
    Optional<SessionView> currentEvent();

    /** All live sessions (queueing, playing or restoring). */
    Collection<SessionView> sessions();

    /** Session a player is queued in or playing in. */
    Optional<SessionView> sessionOf(UUID playerId);

    /**
     * Opens an event now.
     *
     * @param arenaId specific arena or {@code null} for a random available one
     * @return the new session, or empty when it could not be started (see server log)
     */
    Optional<SessionView> startEvent(String gameId, String arenaId);

    /** Chooses the game of the next automatic event. */
    void scheduleNext(String gameId);

    /** Milliseconds until the next automatic event, or -1 while automatic events are disabled. */
    long millisUntilNextEvent();

    /** Registers a new game. Add its messages under {@code games.<id>} in messages.yml. */
    void registerGame(GameDefinition definition);

    Collection<GameDefinition> games();

    /** Runtime enable/disable (kept until restart). */
    void setGameEnabled(String gameId, boolean enabled);

    /** Runtime scheduler weight change (kept until restart). */
    void setGameWeight(String gameId, double weight);

    void registerEconomyProvider(EconomyRewardProvider provider);

    /**
     * Registers a Reward Studio custom action: staff can then choose {@code id} as a reward, and this
     * handler runs whenever a player earns it. Pass {@code null} to remove it.
     */
    void registerRewardAction(String id, RewardActionHandler handler);

    void registerBattlePassProvider(BattlePassRewardProvider provider);

    void registerTokenProvider(TokenRewardProvider provider);

    void registerCosmeticProvider(CosmeticRewardProvider provider);

    /** Registers a player state integration (combat tags, scoreboards, nations...). */
    void registerIntegration(PlayerStateIntegration integration);

    /** Loads a player's arcade stats (online or offline). */
    CompletableFuture<PlayerStatsView> stats(UUID playerId);
}
