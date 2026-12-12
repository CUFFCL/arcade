package com.cuffcl.arcade.reward;

import com.cuffcl.arcade.storage.MemoryStorageBackend;
import com.cuffcl.arcade.storage.StorageService;
import com.cuffcl.arcade.support.ArcadeTestBase;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Logger;
import org.bukkit.OfflinePlayer;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RewardServiceTest extends ArcadeTestBase {

    /** Records deposits; can be switched to fail. */
    static final class FakeEconomy implements EconomyRewardProvider {
        final Map<UUID, Long> balances = new HashMap<>();
        boolean failing;

        @Override
        public String id() {
            return "fake";
        }

        @Override
        public boolean deposit(OfflinePlayer player, long amount) {
            if (failing) {
                return false;
            }
            balances.merge(player.getUniqueId(), amount, Long::sum);
            return true;
        }
    }

    private RewardService service(StorageService storage, FakeEconomy economy) {
        RewardService service = new RewardService(storage, core.mainThread(), Logger.getLogger("test"));
        service.registerEconomy(economy);
        return service;
    }

    private static PlannedReward reward(UUID id, String session, String slot, long currency) {
        return new PlannedReward(session, id, "Steve", "hot_potato", slot, currency, 0, 0, false, List.of());
    }

    private void settle(List<CompletableFuture<?>> futures) {
        waitUntil(() -> futures.stream().allMatch(CompletableFuture::isDone), 200);
    }

    @Test
    void eachSlotIsPaidExactlyOnceEvenWhenPaidTwice() {
        StorageService storage = new StorageService(Logger.getLogger("test"), new MemoryStorageBackend());
        FakeEconomy economy = new FakeEconomy();
        RewardService service = service(storage, economy);
        PlayerMock steve = server.addPlayer("Steve");
        List<PlannedReward> plan = List.of(reward(steve.getUniqueId(), "s1", "participation", 100),
                reward(steve.getUniqueId(), "s1", "placement:1", 1500));
        var first = service.payout(plan);
        var second = service.payout(plan);
        settle(List.of(first, second));
        assertEquals(1600, economy.balances.get(steve.getUniqueId()));
        assertTrue(second.join().stream().allMatch(o -> o == RewardService.Outcome.DUPLICATE));
        storage.shutdown();
    }

    @Test
    void databaseLedgerBlocksDuplicatesAfterRestart() {
        MemoryStorageBackend backend = new MemoryStorageBackend();
        StorageService storage = new StorageService(Logger.getLogger("test"), backend);
        FakeEconomy economy = new FakeEconomy();
        PlayerMock steve = server.addPlayer("Steve");
        List<PlannedReward> plan = List.of(reward(steve.getUniqueId(), "s2", "placement:1", 1500));
        var first = service(storage, economy).payout(plan);
        settle(List.of(first));
        var afterRestart = service(storage, economy).payout(plan);
        settle(List.of(afterRestart));
        assertEquals(1500, economy.balances.get(steve.getUniqueId()));
        assertEquals(RewardService.Outcome.DUPLICATE, afterRestart.join().get(0));
        storage.shutdown();
    }

    @Test
    void failedProviderIsRetriedOnJoinAndThenPaidOnce() {
        StorageService storage = new StorageService(Logger.getLogger("test"), new MemoryStorageBackend());
        FakeEconomy economy = new FakeEconomy();
        economy.failing = true;
        RewardService service = service(storage, economy);
        PlayerMock steve = server.addPlayer("Steve");
        var result = service.payout(List.of(reward(steve.getUniqueId(), "s3", "placement:2", 900)));
        settle(List.of(result));
        assertEquals(RewardService.Outcome.FAILED, result.join().get(0));
        assertTrue(economy.balances.isEmpty());
        economy.failing = false;
        service.retryPending(steve);
        waitUntil(() -> economy.balances.containsKey(steve.getUniqueId()), 200);
        server.getScheduler().performTicks(5);
        service.retryPending(steve);
        server.getScheduler().performTicks(10);
        assertEquals(900, economy.balances.get(steve.getUniqueId()), "retried exactly once");
        storage.shutdown();
    }

    @Test
    void rejoiningTwiceQuicklyRetriesAFailedRewardOnlyOnce() {
        StorageService storage = new StorageService(Logger.getLogger("test"), new MemoryStorageBackend());
        FakeEconomy economy = new FakeEconomy();
        economy.failing = true;
        RewardService service = service(storage, economy);
        PlayerMock steve = server.addPlayer("Steve");
        var result = service.payout(List.of(reward(steve.getUniqueId(), "s5", "placement:2", 900)));
        settle(List.of(result));
        economy.failing = false;
        // two joins in quick succession: both pending-reward reads see the FAILED row before either update lands
        service.retryPending(steve);
        service.retryPending(steve);
        waitUntil(() -> economy.balances.containsKey(steve.getUniqueId()), 200);
        server.getScheduler().performTicks(20);
        assertEquals(900, economy.balances.get(steve.getUniqueId()), "paid once, not once per join");
        storage.shutdown();
    }

    @Test
    void throwingProviderDoesNotBreakPayout() {
        StorageService storage = new StorageService(Logger.getLogger("test"), new MemoryStorageBackend());
        RewardService service = new RewardService(storage, core.mainThread(), Logger.getLogger("test"));
        service.registerEconomy(new EconomyRewardProvider() {
            @Override
            public String id() {
                return "broken";
            }

            @Override
            public boolean deposit(OfflinePlayer player, long amount) {
                throw new IllegalStateException("economy down");
            }
        });
        PlayerMock steve = server.addPlayer("Steve");
        List<CompletableFuture<?>> futures = new ArrayList<>();
        futures.add(service.payout(List.of(reward(steve.getUniqueId(), "s4", "participation", 100))));
        settle(futures);
        assertTrue(service.isClaimed("s4", steve.getUniqueId(), "participation"));
        storage.shutdown();
    }
}
