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
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

/**
 * Real playtest: intro loading screens were staggered; some players were in the cinematic while
 * others were still loading. "Teleported" is not "loaded": the gate waits for every client's own
 * report, starts as soon as the last one is in, and never waits longer than 10 seconds.
 */
class LoadingGateTest extends ArcadeTestBase {

    private GameSession start(int[] loadTicks, String prefix) {
        List<PlayerMock> players = new ArrayList<>();
        for (int i = 0; i < loadTicks.length; i++) {
            PlayerMock p = server.addPlayer(prefix + i);
            p.teleport(homeSpot(5.5 + i, 64, 5.5));
            clientLoadTicks.put(p.getName(), loadTicks[i]);
            players.add(p);
        }
        Arena arena = GameArenas.build("hot_potato", arenaWorld, 500, 80, 500);
        arenaWorld.getChunkAt(500 >> 4, 500 >> 4).load();
        core.arenas().put(arena);
        EventScheduler.StartResult result = plugin.scheduler().startNow("hot_potato", arena.id(),
                new SessionOptions(false, 3, "test"));
        assertTrue(result.ok(), result.errorKey());
        for (PlayerMock p : players) {
            assertEquals(GameSession.JoinOutcome.JOINED, result.session().join(p));
        }
        return result.session();
    }

    /** Ticks from the first player's arrival in the arena until the loading phase ends. */
    private long loadingTicks(GameSession session) {
        waitUntil(() -> session.state() == GameState.LOADING
                && session.participants.values().stream().anyMatch(p -> p.teleportedAtTick() >= 0), 1500);
        long from = session.ticks();
        waitUntil(() -> session.state() != GameState.LOADING, 600);
        return session.ticks() - from;
    }

    private void close(GameSession session) {
        session.stop(GameSession.StopReason.ADMIN);
        waitUntil(() -> session.state() == GameState.CLOSED, 600);
    }

    @Test
    void theIntroWaitsForTheSlowestClientThenStartsForEveryoneAtOnce() {
        // ready after 0, 1, 3, 6 and 9 seconds
        GameSession session = start(new int[] {1, 20, 60, 120, 180}, "Late");
        long took = loadingTicks(session);
        int settle = core.config().current().settings().session().minimumReadyTicks();
        int pause = core.config().current().settings().session().syncPauseTicks();
        assertTrue(took >= 180 + settle, "nobody starts before the slowest client loaded: " + took);
        assertTrue(took <= 180 + settle + pause + 4, "and the gate opens right after it: " + took);
        assertTrue(session.participants.values().stream().allMatch(Participant::ready), "everyone was ready");
        close(session);
    }

    @Test
    void whenEveryoneLoadsQuicklyNobodyWaitsTheFullTenSeconds() {
        GameSession session = start(new int[] {1, 5, 30}, "Quick");
        long took = loadingTicks(session);
        assertTrue(took < 60, "three quick clients: the intro starts in about two seconds, not ten: " + took);
        close(session);
    }

    @Test
    void aClientThatNeverReportsIsGivenFourSecondsNotTheWholeWindow() {
        GameSession session = start(new int[] {1, 1, -1}, "Silent");
        long took = loadingTicks(session);
        assertTrue(took >= LoadingPhase.UNREPORTED_READY_TICKS, "the silent client still gets time to load: " + took);
        assertTrue(took < 10 * 20, "but does not hold the match for the whole window: " + took);
        close(session);
    }

    @Test
    void aVerySlowClientNeverHoldsTheMatchLongerThanTenSeconds() {
        GameSession session = start(new int[] {1, 1, 400}, "Stuck");
        long took = loadingTicks(session);
        assertEquals(10, core.config().current().settings().session().loadingMaxSeconds());
        assertTrue(took >= 200 && took <= 200 + 20, "the gate opens at the 10 second limit: " + took);
        assertTrue(session.state().isInArena() && session.state() != GameState.CLOSED, "the match goes on");
        close(session);
    }
}
