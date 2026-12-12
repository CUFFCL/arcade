package com.cuffcl.arcade.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.scheduler.EventScheduler;
import com.cuffcl.arcade.state.GameState;
import com.cuffcl.arcade.support.ArcadeTestBase;
import com.cuffcl.arcade.support.GameArenas;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

/**
 * Real client, real Hexfall match: sprinting off the top floor's edge, the player was caught at the
 * out-of-bounds line while falling and teleported back to the spawn, a free way out of any fall. Over
 * the void the fall decides; only a player with ground under them outside the arena is brought back.
 */
class OpenEdgeTest extends ArcadeTestBase {

    private GameSession running(Arena arena, List<PlayerMock> players) {
        EventScheduler.StartResult result = plugin.scheduler().startNow("hexfall", arena.id(),
                new SessionOptions(false, 3, "test"));
        assertTrue(result.ok(), result.errorKey());
        for (PlayerMock p : players) {
            assertEquals(GameSession.JoinOutcome.JOINED, result.session().join(p));
        }
        waitForState(result.session(), GameState.RUNNING, 1500);
        server.getScheduler().performTicks(45);
        return result.session();
    }

    private List<PlayerMock> players() {
        List<PlayerMock> list = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            PlayerMock p = server.addPlayer("Edge" + i);
            p.teleport(homeSpot(5.5 + i, 64, 5.5));
            list.add(p);
        }
        return list;
    }

    @Test
    void aPlayerFallingPastTheBoundsOverTheVoidIsNotBroughtBack() {
        Arena arena = GameArenas.build("hexfall", arenaWorld, 200, 80, 200);
        core.arenas().put(arena);
        List<PlayerMock> players = players();
        GameSession session = running(arena, players);
        PlayerMock faller = players.get(0);
        Location out = new Location(arenaWorld, arena.bounds().maxX() + 6.5, faller.getLocation().getY() - 2, 200.5);
        for (int y = out.getBlockY(); y >= arena.voidLevel(); y--) {
            arenaWorld.getBlockAt(out.getBlockX(), y, out.getBlockZ()).setType(Material.AIR);
        }
        faller.teleport(out);
        server.getScheduler().performTicks(12);
        assertEquals(out.getX(), faller.getLocation().getX(), 0.01, "still where it fell, not back on the spawn");
        session.stop(GameSession.StopReason.ADMIN);
        waitUntil(() -> session.state() == GameState.CLOSED, 600);
    }

    @Test
    void aPlayerOutsideTheBoundsWithGroundUnderThemIsBroughtBack() {
        Arena arena = GameArenas.build("hexfall", arenaWorld, 400, 80, 200);
        core.arenas().put(arena);
        List<PlayerMock> players = players();
        GameSession session = running(arena, players);
        PlayerMock walker = players.get(0);
        Location out = new Location(arenaWorld, arena.bounds().maxX() + 6.5, walker.getLocation().getY(), 200.5);
        arenaWorld.getBlockAt(out.getBlockX(), out.getBlockY() - 1, out.getBlockZ()).setType(Material.STONE);
        walker.teleport(out);
        server.getScheduler().performTicks(12);
        assertTrue(arena.bounds().contains(walker.getLocation().getX(), walker.getLocation().getY(), walker.getLocation().getZ()),
                "back in the arena: " + walker.getLocation());
        session.stop(GameSession.StopReason.ADMIN);
        waitUntil(() -> session.state() == GameState.CLOSED, 600);
    }
}
