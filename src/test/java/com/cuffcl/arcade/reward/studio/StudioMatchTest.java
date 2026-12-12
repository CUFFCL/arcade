package com.cuffcl.arcade.reward.studio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.reward.EconomyRewardProvider;
import com.cuffcl.arcade.session.GameSession;
import com.cuffcl.arcade.session.SessionOptions;
import com.cuffcl.arcade.state.GameState;
import com.cuffcl.arcade.support.ArcadeTestBase;
import com.cuffcl.arcade.support.TestGames;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

/** Studio rewards through real matches: paid for a finished match, never for a cancelled or test one. */
class StudioMatchTest extends ArcadeTestBase {

    /** Deposits of the Studio amount (7) per player; the base rewards.yml currency uses the same economy. */
    private final Map<UUID, Integer> paid = new HashMap<>();
    private Arena arena;

    @BeforeEach
    void rewards() {
        core.rewards().registerEconomy(new EconomyRewardProvider() {
            @Override
            public String id() {
                return "test";
            }

            @Override
            public boolean deposit(OfflinePlayer player, long amount) {
                if (amount == 7) {
                    paid.merge(player.getUniqueId(), 1, Integer::sum);
                }
                return true;
            }
        });
        StudioReward everyone = new StudioReward("tp0001", RewardType.MONEY, "", true, 7, 1.0, "", Map.of());
        StudioReward winner = new StudioReward("tw0001", RewardType.ITEM, "", true, 1, 1.0, ItemCodec.encode(new ItemStack(Material.DIAMOND)),
                Map.of());
        core.studio().edit(c -> c.editRewards(StudioConfig.DEFAULTS, RewardCondition.parse("participation"), l -> List.of(everyone))
                .editRewards(StudioConfig.DEFAULTS, RewardCondition.parse("win"), l -> List.of(winner)), "test", "setup");
    }

    private GameSession open(boolean testMode) {
        registerTestGame();
        if (arena == null) {
            arena = createArena("studio", TestGames.ID, arenaWorld, 100, 65, 100, 8);
        }
        return plugin.scheduler().startNow(TestGames.ID, "studio", new SessionOptions(testMode, 1, "test")).session();
    }

    private List<PlayerMock> players(int n) {
        List<PlayerMock> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            PlayerMock p = server.addPlayer("S" + i);
            p.teleport(homeSpot(i * 3 + 0.5, 70, 40.5));
            out.add(p);
        }
        return out;
    }

    private static int diamonds(PlayerMock p) {
        int n = 0;
        for (ItemStack s : p.getInventory().getStorageContents()) {
            if (s != null && s.getType() == Material.DIAMOND) {
                n += s.getAmount();
            }
        }
        return n;
    }

    @Test
    void aFinishedMatchPaysEveryoneOnceAndOnlyTheWinnerTheItemAtHome() {
        TestGames.SCRIPT.eliminateAtTick = 40;
        GameSession session = open(false);
        List<PlayerMock> p = players(3);
        p.forEach(session::join);
        // the scripted game knocks out one player at a tick: once at 40, then again at 80, leaving a winner
        waitUntil(() -> session.alivePlayers().size() == 2, 1600);
        TestGames.SCRIPT.eliminateAtTick = 80;
        waitUntil(() -> session.state() == GameState.CLOSED, 2400);
        server.getScheduler().performTicks(40);
        UUID winner = session.finalRanking().get(0);
        for (PlayerMock player : p) {
            assertEquals(1, paid.get(player.getUniqueId()), player.getName() + " took part: paid once");
            assertEquals(player.getUniqueId().equals(winner) ? 1 : 0, diamonds(player), player.getName());
        }
    }

    @Test
    void aCancelledMatchPaysNothing() {
        TestGames.SCRIPT.eliminateAtTick = 100_000;
        GameSession session = open(false);
        List<PlayerMock> p = players(3);
        p.forEach(session::join);
        waitForState(session, GameState.RUNNING, 1200);
        session.stop(GameSession.StopReason.ADMIN);
        waitUntil(() -> session.state() == GameState.CLOSED, 800);
        server.getScheduler().performTicks(40);
        assertTrue(paid.isEmpty(), "stopped by staff: no rewards " + paid);
        p.forEach(player -> assertEquals(0, diamonds(player)));
    }

    @Test
    void aStaffTestMatchPaysNothing() {
        TestGames.SCRIPT.eliminateAtTick = 40;
        GameSession session = open(true);
        List<PlayerMock> p = players(3);
        p.forEach(session::join);
        // the scripted game knocks out one player at a tick: once at 40, then again at 80, leaving a winner
        waitUntil(() -> session.alivePlayers().size() == 2, 1600);
        TestGames.SCRIPT.eliminateAtTick = 80;
        waitUntil(() -> session.state() == GameState.CLOSED, 2400);
        server.getScheduler().performTicks(40);
        assertTrue(paid.isEmpty(), "a test match: no rewards " + paid);
        p.forEach(player -> assertEquals(0, diamonds(player)));
    }
}
