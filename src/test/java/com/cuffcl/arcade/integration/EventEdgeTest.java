package com.cuffcl.arcade.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.scheduler.EventScheduler;
import com.cuffcl.arcade.session.GameSession;
import com.cuffcl.arcade.session.SessionOptions;
import com.cuffcl.arcade.state.GameState;
import com.cuffcl.arcade.support.ArcadeTestBase;
import com.cuffcl.arcade.support.TestGames;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

/** Queue limits and overlapping admin commands around one event. */
class EventEdgeTest extends ArcadeTestBase {

    private GameSession start(Arena arena) {
        EventScheduler.StartResult result = plugin.scheduler().startNow(TestGames.ID, arena.id(),
                new SessionOptions(false, 5, "test"));
        assertTrue(result.ok(), "event should start: " + result.errorKey());
        return result.session();
    }

    @Test
    void theQueueRefusesPlayersBeyondTheMaximum() {
        registerTestGame();
        Arena arena = createArena("full", TestGames.ID, arenaWorld, 100, 65, 100, 8);
        int max = core.config().current().game(TestGames.ID).maxPlayers();
        GameSession session = start(arena);
        List<PlayerMock> players = new ArrayList<>();
        for (int i = 0; i < max; i++) {
            PlayerMock p = server.addPlayer("P" + i);
            players.add(p);
            assertEquals(GameSession.JoinOutcome.JOINED, session.join(p));
        }
        PlayerMock extra = server.addPlayer("Extra");
        assertEquals(GameSession.JoinOutcome.FULL, session.join(extra));
        assertNull(core.sessions().sessionOf(extra), "a refused player is not bound to the event");
        assertEquals(GameSession.JoinOutcome.ALREADY_QUEUED, session.join(players.get(0)));
        session.stop(GameSession.StopReason.ADMIN);
        waitUntil(() -> session.state() == GameState.CLOSED, 2000);
    }

    @Test
    void leavingTheQueueLeavesNoTraceAndAllowsRejoining() {
        registerTestGame();
        Arena arena = createArena("leave", TestGames.ID, arenaWorld, 100, 65, 100, 8);
        PlayerMock alice = server.addPlayer("Alice");
        alice.getInventory().setItem(0, new ItemStack(Material.APPLE, 5));
        GameSession session = start(arena);
        assertEquals(GameSession.JoinOutcome.JOINED, session.join(alice));
        assertTrue(session.leaveQueue(alice));
        assertNull(core.sessions().sessionOf(alice));
        assertFalse(session.leaveQueue(alice), "leaving twice is a no-op");
        assertEquals(GameSession.JoinOutcome.JOINED, session.join(alice));
        assertEquals(5, alice.getInventory().getItem(0).getAmount());
        session.stop(GameSession.StopReason.ADMIN);
        waitUntil(() -> session.state() == GameState.CLOSED, 2000);
        assertNull(core.sessions().sessionOf(alice));
    }

    @Test
    void exactlyTheMinimumStartsTheMatch() {
        registerTestGame();
        TestGames.SCRIPT.eliminateAtTick = 100_000;
        Arena arena = createArena("min", TestGames.ID, arenaWorld, 100, 65, 100, 8);
        int min = core.config().current().game(TestGames.ID).minPlayers();
        GameSession session = start(arena);
        for (int i = 0; i < min; i++) {
            session.join(server.addPlayer("M" + i));
        }
        waitForState(session, GameState.RUNNING, 1200);
        session.stop(GameSession.StopReason.ADMIN);
        waitUntil(() -> session.state() == GameState.CLOSED, 2000);
    }

    @Test
    void overlappingAdminCommandsAreSafe() {
        registerTestGame();
        TestGames.SCRIPT.eliminateAtTick = 100_000;
        Arena arena = createArena("busy", TestGames.ID, arenaWorld, 100, 65, 100, 8);
        PlayerMock alice = server.addPlayer("Alice");
        PlayerMock bob = server.addPlayer("Bob");
        alice.teleport(homeSpot(4.5, 70, 4.5));
        alice.getInventory().setItem(3, new ItemStack(Material.GOLD_INGOT, 7));
        GameSession session = start(arena);
        EventScheduler.StartResult second = plugin.scheduler().startNow(TestGames.ID, arena.id(),
                new SessionOptions(false, 5, "test"));
        assertFalse(second.ok(), "a second start on the same arena is refused");
        session.join(alice);
        session.join(bob);
        waitForState(session, GameState.RUNNING, 1200);
        // two stops in the same tick, then another while it is still closing
        server.dispatchCommand(server.getConsoleSender(), "minigame stop");
        server.dispatchCommand(server.getConsoleSender(), "minigame stop");
        server.getScheduler().performTicks(1);
        server.dispatchCommand(server.getConsoleSender(), "minigame stop");
        waitUntil(() -> session.state() == GameState.CLOSED, 2000);
        waitUntil(() -> !core.arenas().isInUse(arena.id()), 200);
        assertEquals("world", alice.getWorld().getName());
        assertEquals(4.5, alice.getLocation().getX(), 1.0E-6);
        assertEquals(7, alice.getInventory().getItem(3).getAmount(), "restored exactly once, nothing duplicated");
        assertFalse(core.journal().has(alice.getUniqueId()));
        assertTrue(start(arena).state() != GameState.CLOSED, "the arena can host the next event");
    }
}
