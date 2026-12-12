package com.cuffcl.arcade.integration;

import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.session.GameSession;
import com.cuffcl.arcade.session.SessionOptions;
import com.cuffcl.arcade.state.GameState;
import com.cuffcl.arcade.support.ArcadePlayerMock;
import com.cuffcl.arcade.support.ArcadeTestBase;
import com.cuffcl.arcade.support.TestGames;
import java.util.UUID;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Seen on a live Paper server: right after an intro a player had left spectator mode but Paper still
 * reported the camera entity as spectator target, and clearing it threw "Player must be in spectator
 * mode". That exception broke the restore phase and left the player in the arena.
 */
class StaleCameraRestoreTest extends ArcadeTestBase {

    /** Behaves like Paper's CraftPlayer for spectator targets. */
    static final class PaperLikePlayer extends ArcadePlayerMock {
        Entity staleCamera;

        PaperLikePlayer(ServerMock server, String name) {
            super(server, name, UUID.randomUUID());
        }

        @Override
        public Entity getSpectatorTarget() {
            return staleCamera != null ? staleCamera : super.getSpectatorTarget();
        }

        @Override
        public void setSpectatorTarget(Entity entity) {
            if (getGameMode() != GameMode.SPECTATOR) {
                throw new IllegalArgumentException("Player must be in spectator mode");
            }
            staleCamera = null;
            super.setSpectatorTarget(entity);
        }
    }

    @Test
    void aStaleCameraNeverStopsThePlayerFromGoingHome() {
        registerTestGame();
        TestGames.SCRIPT.eliminateAtTick = 100_000;
        Arena arena = createArena("stale", TestGames.ID, arenaWorld, 100, 65, 100, 8);
        PaperLikePlayer alice = new PaperLikePlayer(server, "Alice");
        server.addPlayer(alice);
        PlayerMock bob = server.addPlayer("Bob");
        alice.teleport(homeSpot(20.5, 70, 20.5));
        bob.teleport(homeSpot(-20.5, 70, -20.5));
        alice.setGameMode(GameMode.SURVIVAL);
        alice.getInventory().setItem(0, new ItemStack(Material.DIAMOND_SWORD));
        GameSession session = plugin.scheduler().startNow(TestGames.ID, arena.id(), new SessionOptions(false, 2, "test")).session();
        session.join(alice);
        session.join(bob);
        waitForState(session, GameState.RUNNING, 1500);
        ItemDisplay camera = arenaWorld.spawn(new Location(arenaWorld, 100, 70, 100), ItemDisplay.class);
        alice.staleCamera = camera;
        assertNotNull(alice.getSpectatorTarget());
        session.stop(GameSession.StopReason.ADMIN);
        waitUntil(() -> session.state() == GameState.CLOSED, 600);
        waitUntil(() -> "world".equals(alice.getWorld().getName()), 200);
        assertEquals(20.5, alice.getLocation().getX(), 1.0E-6);
        assertEquals(GameMode.SURVIVAL, alice.getGameMode());
        assertEquals(Material.DIAMOND_SWORD, alice.getInventory().getItem(0).getType(), "own inventory restored");
        assertTrue(core.sessions().all().isEmpty());
        assertEquals(0, core.sessions().boundPlayers());
    }
}
