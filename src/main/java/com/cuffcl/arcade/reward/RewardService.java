package com.cuffcl.arcade.reward;

import com.cuffcl.arcade.config.RewardSettings;
import com.cuffcl.arcade.reward.provider.CommandRewardProvider;
import com.cuffcl.arcade.reward.provider.InternalTokenProvider;
import com.cuffcl.arcade.reward.provider.VaultEconomyProvider;
import com.cuffcl.arcade.stats.ProfileService;
import com.cuffcl.arcade.storage.StorageBackend;
import com.cuffcl.arcade.storage.StorageService;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.function.Predicate;
import com.cuffcl.arcade.api.event.ArcadeRewardEvent;
import com.cuffcl.arcade.reward.provider.VaultPermissionProvider;
import com.cuffcl.arcade.reward.studio.Placeholders;
import com.cuffcl.arcade.reward.studio.RewardStudio;
import com.cuffcl.arcade.reward.studio.StudioDelivery;
import com.cuffcl.arcade.reward.studio.StudioReward;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

/**
 * Delivers planned rewards exactly once. Every slot is claimed in an in-memory ledger and in the
 * database ledger (unique key) before delivery; failed deliveries are recorded and retried when
 * the player next joins.
 */
public final class RewardService {

    /** Outcome of delivering one slot. */
    public enum Outcome { DELIVERED, DUPLICATE, FAILED, WAITING, WITHHELD }

    /** Tells a player about a Reward Studio reward: {@code key} is a messages.yml key under {@code rewards.}. */
    @FunctionalInterface
    public interface Notifier {
        void tell(Player player, String key, String label);
    }

    private final StorageService storage;
    private final Executor main;
    private final Logger logger;
    private final Set<String> claimed = new HashSet<>();
    /** Pending rewards being retried or already retried successfully in this process (main thread only). */
    private final Set<String> retried = new HashSet<>();
    private EconomyRewardProvider economy;
    private BattlePassRewardProvider battlePass;
    private TokenRewardProvider tokens;
    private CosmeticRewardProvider cosmetic;
    private boolean economyExternal;
    private boolean battlePassExternal;
    private boolean tokensExternal;
    private boolean cosmeticExternal;
    private int maxAttempts = 3;
    private RewardStudio studio;
    private VaultPermissionProvider permissions;
    private Predicate<Player> atHome = p -> true;
    private Notifier notifier = (p, k, l) -> { };
    /** Studio rewards that wait for their player (home, or room), delivered as soon as possible. */
    private final Map<UUID, Map<String, PlannedReward>> waiting = new HashMap<>();
    /** Slots delivered during this uptime: a ledger row not yet updated on disk is never paid again. */
    private final Set<String> delivered = new HashSet<>();

    public RewardService(StorageService storage, Executor main, Logger logger) {
        this.storage = storage;
        this.main = main;
        this.logger = logger;
    }

    /** (Re)creates default providers from configuration, keeping providers registered through the API. */
    public void configure(RewardSettings settings, ProfileService profiles) {
        RewardSettings.Providers p = settings.providers();
        maxAttempts = p.maxDeliveryAttempts();
        if (!economyExternal) {
            economy = switch (p.currency()) {
                case VAULT -> {
                    VaultEconomyProvider vault = VaultEconomyProvider.tryCreate(logger);
                    if (vault == null) {
                        logger.warning("Currency rewards use Vault, but no Vault economy is available; currency rewards are disabled");
                    }
                    yield vault;
                }
                case COMMAND -> new CommandRewardProvider("currency-command", p.currencyCommand(), logger);
                case NONE -> null;
            };
        }
        if (!battlePassExternal) {
            battlePass = p.battlePass() == RewardSettings.ExternalMode.COMMAND
                    ? new CommandRewardProvider("battlepass-command", p.battlePassCommand(), logger) : null;
        }
        if (!tokensExternal) {
            tokens = switch (p.tokens()) {
                case INTERNAL -> new InternalTokenProvider(profiles);
                case COMMAND -> new CommandRewardProvider("tokens-command", p.tokensCommand(), logger);
                case NONE -> null;
            };
        }
        if (!cosmeticExternal) {
            cosmetic = p.cosmetic() == RewardSettings.ExternalMode.COMMAND
                    ? new CommandRewardProvider("cosmetic-command", p.cosmeticCommand(), logger) : null;
        }
    }

    /** Connects the Reward Studio: where its rewards come from, and how to tell a player is home. */
    public void studio(RewardStudio studio, Predicate<Player> atHome, Notifier notifier) {
        this.studio = studio;
        this.atHome = atHome;
        this.notifier = notifier;
        this.permissions = VaultPermissionProvider.tryCreate(logger);
    }

    /** The environment Studio rewards are delivered with (also used for tests from the editor). */
    public StudioDelivery.Env studioEnv() {
        return new StudioDelivery.Env(economy, permissions, atHome, studio == null ? Map.of() : studio.actions(),
                studio == null ? RewardStudio.DEFAULT_BRIDGE : studio.bridgeCommand(), logger);
    }

    public void registerEconomy(EconomyRewardProvider provider) {
        economy = provider;
        economyExternal = provider != null;
    }

    public void registerBattlePass(BattlePassRewardProvider provider) {
        battlePass = provider;
        battlePassExternal = provider != null;
    }

    public void registerTokens(TokenRewardProvider provider) {
        tokens = provider;
        tokensExternal = provider != null;
    }

    public void registerCosmetic(CosmeticRewardProvider provider) {
        cosmetic = provider;
        cosmeticExternal = provider != null;
    }

    public String describeProviders() {
        return "economy=" + name(economy) + ", battlepass=" + name(battlePass) + ", tokens=" + name(tokens)
                + ", cosmetic=" + name(cosmetic);
    }

    private static String name(RewardProvider p) {
        return p == null ? "off" : p.id();
    }

    private static String key(PlannedReward r) {
        return r.sessionId() + "|" + r.playerId() + "|" + r.slot();
    }

    /** Pays out a plan. Completes once every slot has been attempted. */
    public CompletableFuture<List<Outcome>> payout(List<PlannedReward> plan) {
        List<CompletableFuture<Outcome>> futures = new ArrayList<>();
        for (PlannedReward reward : plan) {
            futures.add(payoutOne(reward));
        }
        return CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new))
                .thenApply(v -> futures.stream().map(CompletableFuture::join).toList());
    }

    public CompletableFuture<Outcome> payoutOne(PlannedReward reward) {
        if (!claimed.add(key(reward))) {
            return CompletableFuture.completedFuture(Outcome.DUPLICATE);
        }
        ArcadeRewardEvent.Earned earned = new ArcadeRewardEvent.Earned(reward.playerId(), reward.playerName(), reward.gameId(),
                reward.sessionId(), reward.slot());
        try {
            Bukkit.getPluginManager().callEvent(earned);
        } catch (RuntimeException ex) {
            logger.log(Level.WARNING, "A plugin failed while handling a reward event", ex);
        }
        if (earned.isCancelled()) {
            audit(reward, "WITHHELD", "cancelled by another plugin");
            return CompletableFuture.completedFuture(Outcome.WITHHELD);
        }
        String payload = reward.encode();
        return storage.submit("claim reward", b -> b.claimReward(reward.sessionId(), reward.playerId(), reward.slot(), payload))
                .handle((fresh, ex) -> {
                    if (ex != null) {
                        logger.warning("Reward ledger unavailable for " + key(reward)
                                + "; delivering with in-memory protection only");
                        return true;
                    }
                    return fresh;
                })
                .thenApplyAsync(fresh -> {
                    if (!fresh) {
                        logger.warning("Blocked duplicate reward payout " + key(reward));
                        return Outcome.DUPLICATE;
                    }
                    StorageBackend.RewardStatus status = attempt(reward);
                    return switch (status) {
                        case DELIVERED -> Outcome.DELIVERED;
                        case WAITING -> Outcome.WAITING;
                        default -> Outcome.FAILED;
                    };
                }, main);
    }

    /** Delivers a slot once on the main thread; records the result in the ledger, the audit log and an event. */
    private StorageBackend.RewardStatus attempt(PlannedReward reward) {
        String key = key(reward);
        if (delivered.contains(key)) {
            return StorageBackend.RewardStatus.DELIVERED;
        }
        StorageBackend.RewardStatus status;
        String detail;
        if (reward.studio().isEmpty()) {
            boolean ok = deliver(reward);
            status = ok ? StorageBackend.RewardStatus.DELIVERED : StorageBackend.RewardStatus.FAILED;
            detail = describe(reward);
        } else {
            StudioDelivery.Outcome outcome = deliverStudio(reward);
            status = switch (outcome.result()) {
                case DELIVERED -> StorageBackend.RewardStatus.DELIVERED;
                case WAITING -> StorageBackend.RewardStatus.WAITING;
                case FAILED -> StorageBackend.RewardStatus.FAILED;
            };
            detail = outcome.detail();
        }
        if (status == StorageBackend.RewardStatus.DELIVERED) {
            delivered.add(key);
            Map<String, PlannedReward> mine = waiting.get(reward.playerId());
            if (mine != null) {
                mine.remove(key);
            }
        } else if (status == StorageBackend.RewardStatus.WAITING) {
            waiting.computeIfAbsent(reward.playerId(), k -> new LinkedHashMap<>()).put(key, reward);
        }
        StorageBackend.RewardStatus stored = status;
        storage.submit("update reward", b -> {
            b.updateReward(reward.sessionId(), reward.playerId(), reward.slot(), stored);
            return null;
        });
        audit(reward, status.name(), detail);
        try {
            Bukkit.getPluginManager().callEvent(new ArcadeRewardEvent.Delivered(reward.playerId(), reward.playerName(),
                    reward.gameId(), reward.sessionId(), reward.slot(), status.name()));
        } catch (RuntimeException ex) {
            logger.log(Level.WARNING, "A plugin failed while handling a reward event", ex);
        }
        return status;
    }

    private StudioDelivery.Outcome deliverStudio(PlannedReward reward) {
        StudioDelivery.Outcome last = null;
        for (String encoded : reward.studio()) {
            StudioReward r;
            try {
                r = StudioReward.decode(encoded);
            } catch (RuntimeException ex) {
                return new StudioDelivery.Outcome(StudioDelivery.Result.FAILED, "unreadable reward in the ledger");
            }
            OfflinePlayer off = Bukkit.getOfflinePlayer(reward.playerId());
            String name = off.getName() == null ? reward.playerName() : off.getName();
            Placeholders.Values values = new Placeholders.Values(name, reward.playerId(), reward.gameId(), reward.sessionId(),
                    reward.place(), reward.arena());
            last = StudioDelivery.deliver(r, values, studioEnv(), false);
            Player online = Bukkit.getPlayer(reward.playerId());
            String label = r.label().isEmpty() ? r.type().label() : r.label();
            if (online != null) {
                switch (last.result()) {
                    case DELIVERED -> notifier.tell(online, "studio-delivered", label);
                    case WAITING -> {
                        if (last.detail().startsWith("inventory full")) {
                            notifier.tell(online, "studio-waiting-room", label);
                        }
                    }
                    case FAILED -> notifier.tell(online, "studio-failed", label);
                    default -> {
                        // nothing to say
                    }
                }
            }
        }
        return last == null ? new StudioDelivery.Outcome(StudioDelivery.Result.DELIVERED, "nothing to deliver") : last;
    }

    private static String describe(PlannedReward r) {
        return "currency=" + r.currency() + " xp=" + r.battlePassXp() + " tokens=" + r.tokens() + " cosmetic=" + r.cosmetic()
                + " commands=" + r.commands().size();
    }

    private void audit(PlannedReward r, String result, String detail) {
        if (studio != null) {
            studio.audit("REWARD match=" + r.sessionId() + " player=" + r.playerName() + "/" + r.playerId() + " game=" + r.gameId()
                    + " slot=" + r.slot() + " result=" + result + " " + detail);
        }
    }

    /** Delivers every component of a reward on the main thread. Returns false if any part failed. */
    boolean deliver(PlannedReward reward) {
        OfflinePlayer player = Bukkit.getOfflinePlayer(reward.playerId());
        boolean ok = true;
        try {
            if (reward.currency() > 0 && economy != null) {
                ok &= economy.isAvailable() && economy.deposit(player, reward.currency());
            }
            if (reward.battlePassXp() > 0 && battlePass != null) {
                ok &= battlePass.isAvailable() && battlePass.grantXp(player, reward.battlePassXp());
            }
            if (reward.tokens() > 0 && tokens != null) {
                ok &= tokens.isAvailable() && tokens.grantTokens(player, reward.tokens());
            }
            if (reward.cosmetic() && cosmetic != null) {
                ok &= cosmetic.isAvailable() && cosmetic.grantCosmetic(player, reward.gameId());
            }
            for (String command : reward.commands()) {
                String name = player.getName() == null ? reward.playerName() : player.getName();
                if (!safePlayerName(name)) {
                    logger.severe("Reward command skipped for " + reward.playerId() + ": unsafe player name");
                    ok = false;
                    continue;
                }
                ok &= Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command.replace("{player}", name)
                        .replace("{uuid}", reward.playerId().toString()));
            }
        } catch (RuntimeException ex) {
            logger.log(Level.SEVERE, "Reward provider failed for " + key(reward), ex);
            ok = false;
        }
        if (!ok) {
            logger.warning("Reward delivery failed for " + key(reward) + "; it will be retried when the player joins");
        }
        return ok;
    }

    /** Names substituted into console commands: Java/Bedrock-proxy name characters only, no spaces. */
    static boolean safePlayerName(String name) {
        return name != null && name.matches("[A-Za-z0-9_.*-]{1,32}");
    }

    /** Delivers what waits in memory for this player right now (they just came home or made room). Main thread. */
    public int deliverWaiting(Player player) {
        Map<String, PlannedReward> mine = waiting.get(player.getUniqueId());
        if (mine == null || mine.isEmpty()) {
            return 0;
        }
        int done = 0;
        for (PlannedReward reward : new ArrayList<>(mine.values())) {
            if (attempt(reward) == StorageBackend.RewardStatus.DELIVERED) {
                done++;
            }
        }
        return done;
    }

    /** Number of rewards waiting in memory for a player (tests and the claim command). */
    public int waitingCount(UUID playerId) {
        Map<String, PlannedReward> mine = waiting.get(playerId);
        return mine == null ? 0 : mine.size();
    }

    /** Retries failed and waiting deliveries for a player (on join, on coming home, on /minigame claim). */
    public void retryPending(Player player) {
        UUID id = player.getUniqueId();
        deliverWaiting(player);
        storage.submit("pending rewards", b -> b.pendingRewards(id)).thenAcceptAsync(pending -> {
            for (StorageBackend.PendingReward p : pending) {
                if (p.attempts() >= maxAttempts) {
                    continue;
                }
                PlannedReward reward = PlannedReward.decode(p.sessionId(), p.playerId(), p.slot(), p.payload());
                // two quick joins can both read the same row before either update is stored
                String key = key(reward);
                if (delivered.contains(key) || !retried.add(key)) {
                    continue;
                }
                StorageBackend.RewardStatus status = attempt(reward);
                if (status != StorageBackend.RewardStatus.DELIVERED) {
                    retried.remove(key);
                } else {
                    logger.info("Delivered a pending reward " + p.sessionId() + "/" + p.slot() + " to " + player.getName());
                }
            }
        }, main).exceptionally(ex -> {
            logger.log(Level.WARNING, "Could not check pending rewards for " + player.getName(), ex);
            return null;
        });
    }

    /** Whether a slot was already claimed during this uptime (diagnostics/tests). */
    public boolean isClaimed(String sessionId, UUID playerId, String slot) {
        return claimed.contains(sessionId + "|" + playerId + "|" + slot);
    }
}
