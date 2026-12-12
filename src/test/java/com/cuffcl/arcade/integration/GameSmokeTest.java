package com.cuffcl.arcade.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.api.event.ArcadeMatchEndEvent;
import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.arena.ValidationReport;
import com.cuffcl.arcade.scheduler.EventScheduler;
import com.cuffcl.arcade.session.GameSession;
import com.cuffcl.arcade.session.SessionOptions;
import com.cuffcl.arcade.state.GameState;
import com.cuffcl.arcade.support.ArcadeTestBase;
import com.cuffcl.arcade.support.GameArenas;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.bukkit.Material;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

/**
 * Runs every built-in game through a full mocked match: queue, preparation, loading, intro
 * cinematic, countdown, gameplay, overtime, disconnects, a last player standing and restoration.
 */
class GameSmokeTest extends ArcadeTestBase {

    static Stream<String> games() {
        return Stream.of("hot_potato", "balley", "pulse_tiles", "hexfall", "beacon_blitz", "core_collapse",
                "meteor_panic", "simon_says", "void_gaze", "rift_run", "time_bomb");
    }

    /** Captures match end outcomes. */
    public static final class Outcomes implements Listener {
        final List<ArcadeMatchEndEvent.Outcome> seen = new ArrayList<>();

        @EventHandler
        public void onEnd(ArcadeMatchEndEvent event) {
            seen.add(event.outcome());
        }
    }

    private Outcomes listen() {
        Outcomes outcomes = new Outcomes();
        server.getPluginManager().registerEvents(outcomes, plugin);
        return outcomes;
    }

    private List<PlayerMock> players(int n) {
        List<PlayerMock> list = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            PlayerMock p = server.addPlayer("P" + i);
            p.teleport(homeSpot(10.5 + i, 70, 10.5));
            p.getInventory().setItem(4, new ItemStack(Material.DIAMOND, i + 1));
            list.add(p);
        }
        return list;
    }

    private GameSession start(String gameId, Arena arena, List<PlayerMock> players) {
        core.arenas().put(arena);
        ValidationReport report = core.arenas().validate(arena);
        assertTrue(report.isValid(), gameId + " test arena invalid: " + report.failures());
        EventScheduler.StartResult result = plugin.scheduler().startNow(gameId, arena.id(), new SessionOptions(false, 3, "test"));
        assertTrue(result.ok(), gameId + ": " + result.errorKey());
        for (PlayerMock p : players) {
            assertEquals(GameSession.JoinOutcome.JOINED, result.session().join(p));
        }
        return result.session();
    }

    private void assertHome(List<PlayerMock> players) {
        for (int i = 0; i < players.size(); i++) {
            PlayerMock p = players.get(i);
            if (!p.isOnline()) {
                continue;
            }
            int index = i;
            waitUntil(() -> "world".equals(p.getWorld().getName()), 200);
            assertEquals(10.5 + index, p.getLocation().getX(), 1.0E-6, p.getName() + " returned to the exact spot");
            assertEquals(index + 1, p.getInventory().getItem(4).getAmount(), "own inventory restored");
        }
    }

    @ParameterizedTest
    @MethodSource("games")
    void fullMatchWithOvertimeDisconnectsAndAWinner(String gameId) {
        Outcomes outcomes = listen();
        List<PlayerMock> players = players(4);
        Arena arena = GameArenas.build(gameId, arenaWorld, 200, 65, 200);
        GameSession session = start(gameId, arena, players);
        waitForState(session, GameState.RUNNING, 1500);
        server.getScheduler().performTicks(200);
        assertTrue(session.state().isPlaying() || session.state() == GameState.FINISHING
                || session.state() == GameState.RESTORING || session.state() == GameState.CLOSED,
                gameId + " stopped unexpectedly: " + session.state());
        if (session.state() == GameState.RUNNING) {
            assertTrue(session.forceOvertime());
            server.getScheduler().performTicks(160);
        }
        assertFalse(outcomes.seen.contains(ArcadeMatchEndEvent.Outcome.ERROR), gameId + " raised an error");

        PlayerMock leaver = players.get(0);
        leaver.disconnect();
        server.getScheduler().performTicks(5);
        leaver.reconnect();
        waitUntil(() -> "world".equals(leaver.getWorld().getName()) && !core.journal().has(leaver.getUniqueId()), 300);
        assertEquals(1, leaver.getInventory().getItem(4).getAmount(), "no duplication on reconnect");

        for (int i = 1; i < players.size() - 1 && session.state() != GameState.CLOSED; i++) {
            players.get(i).disconnect();
            server.getScheduler().performTicks(3);
        }
        waitUntil(() -> session.state() == GameState.CLOSED, 1200);
        assertFalse(outcomes.seen.contains(ArcadeMatchEndEvent.Outcome.ERROR), gameId + " raised an error");
        assertHome(players);
        assertEquals(0, session.entities().count(), gameId + " left display entities behind");
        assertEquals(0, session.tasks().activeCount(), gameId + " left tasks behind");
        waitUntil(() -> !core.arenas().isInUse(arena.id()), 200);
        assertEquals(0, core.sessions().boundPlayers());
        PlayerMock winner = players.get(players.size() - 1);
        waitUntil(() -> !core.journal().has(winner.getUniqueId()), 200);
        if (gameId.equals("pulse_tiles")) {
            assertEquals(Material.RED_CONCRETE, arenaWorld.getBlockAt(202, 64, 202).getType(), "tiles restored");
        }
        if (gameId.equals("hexfall")) {
            assertEquals(Material.STONE, arenaWorld.getBlockAt(200, 64, 200).getType(), "hexfall floor restored");
        }
    }

    @ParameterizedTest
    @MethodSource("games")
    void staffStopMidGameReturnsEveryoneWithoutRewards(String gameId) {
        Outcomes outcomes = listen();
        List<PlayerMock> players = players(3);
        Arena arena = GameArenas.build(gameId, arenaWorld, 400, 65, 400);
        GameSession session = start(gameId, arena, players);
        waitForState(session, GameState.RUNNING, 1500);
        server.getScheduler().performTicks(60);
        session.stop(GameSession.StopReason.ADMIN);
        waitUntil(() -> session.state() == GameState.CLOSED, 400);
        assertHome(players);
        assertTrue(outcomes.seen.contains(ArcadeMatchEndEvent.Outcome.CANCELLED));
        assertEquals(0, session.entities().count());
        for (PlayerMock p : players) {
            waitUntil(() -> !core.journal().has(p.getUniqueId()), 200);
        }
    }

    @ParameterizedTest
    @MethodSource("games")
    void everyoneLeavingEndsTheMatchCleanly(String gameId) {
        List<PlayerMock> players = players(3);
        Arena arena = GameArenas.build(gameId, arenaWorld, 600, 65, 600);
        GameSession session = start(gameId, arena, players);
        waitForState(session, GameState.RUNNING, 1500);
        server.getScheduler().performTicks(20);
        for (PlayerMock p : players) {
            p.disconnect();
        }
        waitUntil(() -> session.state() == GameState.CLOSED, 600);
        assertEquals(0, session.entities().count());
        for (PlayerMock p : players) {
            p.reconnect();
        }
        assertHome(players);
    }
}
