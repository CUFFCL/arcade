package com.cuffcl.arcade.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.scheduler.EventScheduler;
import com.cuffcl.arcade.session.GameSession;
import com.cuffcl.arcade.session.SessionOptions;
import com.cuffcl.arcade.state.GameState;
import com.cuffcl.arcade.support.ArcadePlayerMock;
import com.cuffcl.arcade.support.ArcadeTestBase;
import com.cuffcl.arcade.support.TestGames;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.event.world.WorldSaveEvent;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

/**
 * A recovery journal is the only copy of a player's own state (or an arena's blocks) until the
 * restored state is on disk. Deleting it earlier loses everything in a crash: observed on Paper,
 * where players killed right after a match came back as spectators in the arena void without
 * their own inventory.
 */
class JournalDurabilityTest extends ArcadeTestBase {

    private GameSession start(Arena arena) {
        EventScheduler.StartResult result = plugin.scheduler().startNow(TestGames.ID, arena.id(),
                new SessionOptions(false, 5, "test"));
        assertTrue(result.ok(), "event should start: " + result.errorKey());
        return result.session();
    }

    @Test
    void playerDataIsSavedBeforeTheJournalIsDeleted() {
        registerTestGame();
        Arena arena = createArena("durable", TestGames.ID, arenaWorld, 100, 65, 100, 8);
        ArcadePlayerMock alice = (ArcadePlayerMock) server.addPlayer("Alice");
        ArcadePlayerMock bob = (ArcadePlayerMock) server.addPlayer("Bob");
        alice.getInventory().setItem(0, new ItemStack(Material.DIAMOND, 12));
        List<String> problems = new ArrayList<>();
        for (ArcadePlayerMock p : List.of(alice, bob)) {
            p.onSave = saved -> {
                if (!"world".equals(saved.getWorld().getName())) {
                    problems.add(saved.getName() + " saved before arriving home");
                }
                if (!core.journal().has(saved.getUniqueId())) {
                    problems.add(saved.getName() + " journal already gone when the state was saved");
                }
            };
        }
        GameSession session = start(arena);
        session.join(alice);
        session.join(bob);
        waitUntil(() -> session.state() == GameState.CLOSED, 3000);
        waitUntil(() -> !core.journal().has(alice.getUniqueId()) && !core.journal().has(bob.getUniqueId()), 300);
        assertTrue(problems.isEmpty(), problems.toString());
        assertTrue(alice.saves > 0 && bob.saves > 0, "restored state written to disk");
        assertEquals(12, alice.getInventory().getItem(0).getAmount());
    }

    @Test
    void aCrowdArrivingTogetherIsSavedAFewPlayersPerTick() {
        List<ArcadePlayerMock> crowd = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            ArcadePlayerMock p = (ArcadePlayerMock) server.addPlayer("C" + i);
            crowd.add(p);
            core.committer().commit(p.getUniqueId(), "s1");
        }
        server.getScheduler().performTicks(1);
        assertEquals(4, crowd.stream().mapToInt(p -> p.saves).sum(), "synchronous saves are spread over ticks");
        server.getScheduler().performTicks(3);
        assertEquals(10, crowd.stream().mapToInt(p -> p.saves).sum());
        assertEquals(0, core.committer().pending());
    }

    @Test
    void aFailedSaveKeepsTheJournalAndTheNextJoinDoesNotApplyItTwice() {
        registerTestGame();
        Arena arena = createArena("failsave", TestGames.ID, arenaWorld, 100, 65, 100, 8);
        ArcadePlayerMock alice = (ArcadePlayerMock) server.addPlayer("Alice");
        ArcadePlayerMock bob = (ArcadePlayerMock) server.addPlayer("Bob");
        alice.teleport(homeSpot(6.5, 70, 6.5));
        alice.getInventory().setItem(4, new ItemStack(Material.EMERALD, 9));
        alice.failSaves = true;
        GameSession session = start(arena);
        session.join(alice);
        session.join(bob);
        waitUntil(() -> session.state() == GameState.CLOSED, 3000);
        server.getScheduler().performTicks(40);
        assertEquals("world", alice.getWorld().getName());
        assertTrue(core.journal().has(alice.getUniqueId()), "journal kept while the restored state is not on disk");
        // the player picks something up on the main world, then rejoins: the journal must not roll that back
        alice.getInventory().setItem(5, new ItemStack(Material.BREAD, 2));
        alice.failSaves = false;
        alice.disconnect();
        alice.reconnect();
        waitUntil(() -> !core.journal().has(alice.getUniqueId()), 300);
        assertEquals(9, alice.getInventory().getItem(4).getAmount());
        assertEquals(2, alice.getInventory().getItem(5).getAmount(), "already restored: not applied twice");
        assertEquals(6.5, alice.getLocation().getX(), 1.0E-6);
    }

    @Test
    void arenaBlockJournalWaitsUntilTheRestoredBlocksAreSaved() {
        registerTestGame();
        TestGames.SCRIPT.protectRegion = true;
        TestGames.SCRIPT.changeBlock = true;
        Arena arena = createArena("blocksave", TestGames.ID, arenaWorld, 100, 65, 100, 8);
        GameSession session = start(arena);
        session.join(server.addPlayer("Alice"));
        session.join(server.addPlayer("Bob"));
        waitUntil(() -> session.state() == GameState.CLOSED, 3000);
        waitUntil(() -> !core.arenas().isInUse(arena.id()), 200);
        assertEquals(Material.STONE, arenaWorld.getBlockAt(100, 64, 100).getType(), "restored in memory");
        assertTrue(core.arenaJournal().deletePending(arena.id()), "journal kept until the blocks are saved");
        server.getPluginManager().callEvent(new WorldSaveEvent(arenaWorld));
        waitUntil(() -> !core.arenaJournal().deletePending(arena.id()), 400);
        assertFalse(core.arenaJournal().deletePending(arena.id()));
    }
}
