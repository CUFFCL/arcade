package com.cuffcl.arcade.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.scheduler.EventScheduler;
import com.cuffcl.arcade.session.ArcadeTeleporter;
import com.cuffcl.arcade.session.GameSession;
import com.cuffcl.arcade.session.SessionOptions;
import com.cuffcl.arcade.state.GameState;
import com.cuffcl.arcade.support.ArcadeTestBase;
import com.cuffcl.arcade.support.TestGames;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

/**
 * Found on Paper by the seeded chaos soak (seed 11014, Hexfall): the winner was over a hole when
 * the match ended. The results-screen movement lock let them fall, and corrected their moves with
 * a changed move destination, which Paper carries out as a PLUGIN teleport. Below the arena that
 * looked like another plugin teleporting them away: they were released with their own state in
 * the void, fell out of the world and lost their armour.
 */
class FrozenWinnerTest extends ArcadeTestBase {

    private GameSession runningMatch(Arena arena, PlayerMock... players) {
        EventScheduler.StartResult result = plugin.scheduler().startNow(TestGames.ID, arena.id(),
                new SessionOptions(false, 5, "test"));
        assertTrue(result.ok(), result.errorKey());
        GameSession session = result.session();
        for (PlayerMock p : players) {
            session.join(p);
        }
        waitForState(session, GameState.RUNNING, 1200);
        return session;
    }

    @Test
    void theMoveLockNeverLetsAFrozenPlayerFallOutOfTheArena() {
        registerTestGame();
        Arena arena = createArena("frozen", TestGames.ID, arenaWorld, 100, 65, 100, 8);
        PlayerMock first = server.addPlayer("Alice");
        PlayerMock second = server.addPlayer("Bob");
        GameSession session = runningMatch(arena, first, second);
        // the scripted game eliminates one player at tick 40, which ends the match
        waitForState(session, GameState.FINISHING, 1200);
        PlayerMock alice = session.isMovementLocked(first.getUniqueId()) ? first : second;
        assertTrue(session.isMovementLocked(alice.getUniqueId()), "the winner is frozen on the results screen");

        int bottom = arena.bounds().minY();
        Location from = new Location(arenaWorld, 100.5, bottom + 0.2, 100.5);
        Location below = new Location(arenaWorld, 100.5, bottom - 0.6, 100.5);
        PlayerMoveEvent fall = new PlayerMoveEvent(alice, from, below);
        server.getPluginManager().callEvent(fall);
        assertEquals(from.getY(), fall.getTo().getY(), 1.0E-9, "held at the edge of the arena instead of falling out");

        Location settle = new Location(arenaWorld, 100.5, bottom + 0.1, 100.5);
        PlayerMoveEvent land = new PlayerMoveEvent(alice, from, settle);
        server.getPluginManager().callEvent(land);
        assertEquals(settle.getY(), land.getTo().getY(), 1.0E-9, "settling onto the floor stays allowed");
    }

    /**
     * Seed 13009 (Hexfall): an eliminated spectator floating far below the arena quit on the
     * results screen. Their state was restored in place; on rejoin they counted as "not in an
     * arena" (the check stopped 48 blocks under it), so nobody sent them home and they fell out of
     * the world.
     */
    @Test
    void aSpectatorWhoQuitInTheVoidUnderTheArenaIsSentHomeOnRejoin() {
        registerTestGame();
        Arena arena = createArena("deepvoid", TestGames.ID, arenaWorld, 100, 65, 100, 8);
        PlayerMock alice = server.addPlayer("Alice");
        PlayerMock bob = server.addPlayer("Bob");
        alice.teleport(homeSpot(9.5, 70, 9.5));
        bob.teleport(homeSpot(12.5, 70, 12.5));
        GameSession session = runningMatch(arena, alice, bob);
        waitForState(session, GameState.FINISHING, 1200);
        PlayerMock spectator = session.isAlive(alice.getUniqueId()) ? bob : alice;
        double homeX = spectator == alice ? 9.5 : 12.5;
        spectator.setLocation(new Location(arenaWorld, 100.5, arena.bounds().minY() - 170, 100.5));
        spectator.disconnect();
        assertTrue(core.journal().has(spectator.getUniqueId()), "journal kept to send them home on rejoin");
        waitUntil(() -> session.state() == GameState.CLOSED, 2000);
        spectator.reconnect();
        waitUntil(() -> "world".equals(spectator.getWorld().getName()) && !core.journal().has(spectator.getUniqueId()), 300);
        assertEquals(homeX, spectator.getLocation().getX(), 1.0E-6);
    }

    @Test
    void aMoveCorrectionIsRecognisedAsTheArcadesOwnTeleport() {
        PlayerMock alice = server.addPlayer("Alice");
        ArcadeTeleporter teleporter = core.teleporter();
        Location fixed = new Location(arenaWorld, 3.5, 40, 3.5);
        teleporter.expect(alice, fixed);
        assertFalse(teleporter.isOwnTeleport(alice, new Location(arenaWorld, 9, 40, 9)), "another destination is not ours");
        teleporter.expect(alice, fixed);
        assertTrue(teleporter.isOwnTeleport(alice, fixed.clone()));
        assertFalse(teleporter.isOwnTeleport(alice, fixed.clone()), "an expectation is used once");
    }

    @Test
    void aTeleportIntoTheVoidUnderTheArenaNeverReleasesThePlayerThere() {
        registerTestGame();
        TestGames.SCRIPT.eliminateAtTick = 100_000;
        Arena arena = createArena("void", TestGames.ID, arenaWorld, 100, 65, 100, 8);
        PlayerMock alice = server.addPlayer("Alice");
        PlayerMock bob = server.addPlayer("Bob");
        alice.getInventory().setItem(0, new ItemStack(Material.DIAMOND_CHESTPLATE));
        GameSession session = runningMatch(arena, alice, bob);
        Location before = alice.getLocation();
        Location voidSpot = new Location(arenaWorld, 100.5, arena.bounds().minY() - 40, 100.5);
        PlayerTeleportEvent event = new PlayerTeleportEvent(alice, before, voidSpot, PlayerTeleportEvent.TeleportCause.PLUGIN);
        server.getPluginManager().callEvent(event);
        assertTrue(event.isCancelled(), "never hand out the own state over or under the arena");
        assertTrue(session.isAlive(alice.getUniqueId()), "still in the event");
        assertNotNull(core.sessions().sessionOf(alice));
        assertTrue(core.journal().has(alice.getUniqueId()));
        session.stop(GameSession.StopReason.ADMIN);
        waitUntil(() -> session.state() == GameState.CLOSED, 2000);
        assertEquals("world", alice.getWorld().getName());
        assertEquals(Material.DIAMOND_CHESTPLATE, alice.getInventory().getItem(0).getType());
    }
}
