package com.cuffcl.arcade.game.games.riftrun;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.scheduler.EventScheduler;
import com.cuffcl.arcade.session.GameSession;
import com.cuffcl.arcade.session.SessionOptions;
import com.cuffcl.arcade.state.GameState;
import com.cuffcl.arcade.support.ArcadeTestBase;
import com.cuffcl.arcade.support.GameArenas;
import com.cuffcl.arcade.util.Vec3;
import org.bukkit.Location;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

class RiftSoloTest extends ArcadeTestBase {

    @Test
    void aStaffTestWithOnePlayerKeepsPlayingRounds() {
        Arena arena = GameArenas.build("rift_run", arenaWorld, 300, 64, 300);
        core.arenas().put(arena);
        EventScheduler.StartResult result = plugin.scheduler().startNow("rift_run", arena.id(), new SessionOptions(true, 3, "test"));
        assertTrue(result.ok(), result.errorKey());
        GameSession session = result.session();
        PlayerMock tester = server.addPlayer("Tester");
        tester.teleport(homeSpot(20.5, 64, 20.5));
        session.join(tester);
        waitForState(session, GameState.RUNNING, 1500);
        RiftRunGame game = (RiftRunGame) session.game();
        for (int round = 1; round <= 3; round++) {
            int current = round;
            waitUntil(() -> game.round() == current, 400);
            Vec3 safe = game.safeRift();
            assertNotNull(safe, "round " + round + " has a safe rift");
            tester.teleport(new Location(arenaWorld, safe.x(), safe.y(), safe.z()));
        }
        session.stop(GameSession.StopReason.ADMIN);
    }
}
