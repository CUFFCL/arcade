package com.cuffcl.arcade.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.scheduler.EventScheduler;
import com.cuffcl.arcade.state.GameState;
import com.cuffcl.arcade.support.ArcadeTestBase;
import com.cuffcl.arcade.support.GameArenas;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

/**
 * Real client: "You voted to skip the intro" appeared at the end of every intro with no key pressed. Ending
 * the intro releases the camera, Paper reports that as leaving the camera (the same event as sneaking), twice
 * within the double-sneak window. The arcade's own release must never count as a vote.
 */
class CameraReleaseVoteTest extends ArcadeTestBase {

    @Test
    void releasingTheCameraIsNotASkipVoteButSneakingStillIs() {
        Arena arena = GameArenas.build("hot_potato", arenaWorld, 800, 80, 200);
        core.arenas().put(arena);
        List<PlayerMock> players = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            PlayerMock p = server.addPlayer("Rel" + i);
            p.teleport(homeSpot(5.5 + i, 64, 5.5));
            players.add(p);
        }
        EventScheduler.StartResult result = plugin.scheduler().startNow("hot_potato", arena.id(),
                new SessionOptions(false, 3, "test"));
        assertTrue(result.ok(), result.errorKey());
        GameSession session = result.session();
        players.forEach(session::join);
        waitForState(session, GameState.CINEMATIC, 1500);

        session.cameraReleasing(true);
        assertFalse(session.isSkipVoteOpen());
        session.cinematicSneak(players.get(0));
        session.cinematicSneak(players.get(0));
        assertEquals(0, session.skipVoteCount(), "the arcade's own camera release");

        session.cameraReleasing(false);
        session.cinematicSneak(players.get(1));
        session.cinematicSneak(players.get(1));
        assertEquals(1, session.skipVoteCount(), "a real double sneak still votes");

        session.stop(GameSession.StopReason.ADMIN);
        waitUntil(() -> session.state() == GameState.CLOSED, 600);
    }
}
