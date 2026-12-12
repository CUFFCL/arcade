package com.cuffcl.arcade.api;

import com.cuffcl.arcade.ArcadeCore;
import com.cuffcl.arcade.game.GameDefinition;
import com.cuffcl.arcade.integration.PlayerStateIntegration;
import com.cuffcl.arcade.reward.BattlePassRewardProvider;
import com.cuffcl.arcade.reward.CosmeticRewardProvider;
import com.cuffcl.arcade.reward.EconomyRewardProvider;
import com.cuffcl.arcade.reward.TokenRewardProvider;
import com.cuffcl.arcade.scheduler.EventScheduler;
import com.cuffcl.arcade.session.GameSession;
import com.cuffcl.arcade.session.SessionOptions;
import com.cuffcl.arcade.storage.ProfileData;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Default {@link ArcadeApi} implementation. */
public final class ArcadeApiImpl implements ArcadeApi {

    private final ArcadeCore core;
    private final EventScheduler scheduler;

    public ArcadeApiImpl(ArcadeCore core, EventScheduler scheduler) {
        this.core = core;
        this.scheduler = scheduler;
    }

    @Override
    public Optional<SessionView> currentEvent() {
        return core.sessions().openQueue(null).map(s -> s);
    }

    @Override
    public Collection<SessionView> sessions() {
        List<SessionView> out = new ArrayList<>(core.sessions().all());
        return List.copyOf(out);
    }

    @Override
    public Optional<SessionView> sessionOf(UUID playerId) {
        return Optional.ofNullable(core.sessions().sessionOf(playerId));
    }

    @Override
    public Optional<SessionView> startEvent(String gameId, String arenaId) {
        EventScheduler.StartResult result = scheduler.startNow(gameId, arenaId, SessionOptions.forced("api"));
        if (!result.ok()) {
            core.logger().warning("API start of " + gameId + " failed: " + result.errorKey());
            return Optional.empty();
        }
        GameSession session = result.session();
        return Optional.of(session);
    }

    @Override
    public void scheduleNext(String gameId) {
        core.games().find(gameId).ifPresent(def -> scheduler.scheduleNext(def.id()));
    }

    @Override
    public long millisUntilNextEvent() {
        return scheduler.millisUntilNext();
    }

    @Override
    public void registerGame(GameDefinition definition) {
        core.games().register(definition);
        core.config().refreshGames();
        core.logger().info("Registered external game '" + definition.id() + "'");
    }

    @Override
    public Collection<GameDefinition> games() {
        return core.games().all();
    }

    @Override
    public void setGameEnabled(String gameId, boolean enabled) {
        core.games().find(gameId).ifPresent(def -> core.config().overrideEnabled(def.id(), enabled));
    }

    @Override
    public void setGameWeight(String gameId, double weight) {
        core.games().find(gameId).ifPresent(def -> core.config().overrideWeight(def.id(), Math.max(0, weight)));
    }

    @Override
    public void registerRewardAction(String id, RewardActionHandler handler) {
        core.studio().registerAction(id, handler);
    }

    @Override
    public void registerEconomyProvider(EconomyRewardProvider provider) {
        core.rewards().registerEconomy(provider);
    }

    @Override
    public void registerBattlePassProvider(BattlePassRewardProvider provider) {
        core.rewards().registerBattlePass(provider);
    }

    @Override
    public void registerTokenProvider(TokenRewardProvider provider) {
        core.rewards().registerTokens(provider);
    }

    @Override
    public void registerCosmeticProvider(CosmeticRewardProvider provider) {
        core.rewards().registerCosmetic(provider);
    }

    @Override
    public void registerIntegration(PlayerStateIntegration integration) {
        core.integrations().register(integration);
    }

    @Override
    public CompletableFuture<PlayerStatsView> stats(UUID playerId) {
        ProfileData loaded = core.profiles().getIfLoaded(playerId);
        if (loaded != null) {
            return CompletableFuture.completedFuture(PlayerStatsView.of(loaded));
        }
        var settings = core.settings();
        return core.storage().submit("api stats", b -> PlayerStatsView.of(b.loadProfile(playerId, null,
                settings.cinematics().defaultMode(), settings.effects().defaultProfile())));
    }
}
