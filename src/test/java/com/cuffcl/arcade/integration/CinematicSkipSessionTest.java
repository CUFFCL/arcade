package com.cuffcl.arcade.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

/** Majority skip voting on a real session: from loading through the intro, per match. */
class CinematicSkipSessionTest extends ArcadeTestBase {

    private GameSession start(Arena arena, List<PlayerMock> players) {
        EventScheduler.StartResult result = plugin.scheduler().startNow(TestGames.ID, arena.id(),
                new SessionOptions(false, 5, "test"));
        assertTrue(result.ok(), "event should start: " + result.errorKey());
        GameSession session = result.session();
        for (PlayerMock p : players) {
            assertEquals(GameSession.JoinOutcome.JOINED, session.join(p));
        }
        return session;
    }

    private List<PlayerMock> players(int n, String prefix) {
        List<PlayerMock> list = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            PlayerMock p = server.addPlayer(prefix + i);
            p.teleport(homeSpot(i * 3 + 0.5, 64, 0.5));
            list.add(p);
        }
        return list;
    }

    @Test
    void oneOfThreeCannotSkipButTwoOfThreeCan() {
        registerTestGame();
        Arena arena = createArena("skip3", TestGames.ID, arenaWorld, 100, 65, 100, 8);
        List<PlayerMock> ps = players(3, "Three");
        GameSession session = start(arena, ps);
        waitForState(session, GameState.CINEMATIC, 600);
        session.voteSkip(ps.get(0));
        session.voteSkip(ps.get(0));
        server.getScheduler().performTicks(20);
        assertEquals(GameState.CINEMATIC, session.state(), "one vote of three does not skip (2 needed)");
        session.voteSkip(ps.get(1));
        waitForState(session, GameState.COUNTDOWN, 40);
        assertEquals(2, session.skipVoteCount());
        session.stop(GameSession.StopReason.ADMIN);
        waitUntil(() -> session.state() == GameState.CLOSED, 600);
    }

    @Test
    void votesDuringLoadingSkipTheIntroAndALeaverStopsCounting() {
        registerTestGame();
        Arena arena = createArena("skip4", TestGames.ID, arenaWorld, 100, 65, 100, 8);
        List<PlayerMock> ps = players(4, "Four");
        GameSession session = start(arena, ps);
        waitForState(session, GameState.LOADING, 600);
        assertTrue(session.isSkipVoteOpen(), "voting opens with loading");
        session.voteSkip(ps.get(0));
        // the voter disconnects: 0 of 3 votes, 2 needed
        ps.get(0).disconnect();
        session.voteSkip(ps.get(1));
        server.getScheduler().performTicks(2);
        assertTrue(session.isSkipVoteOpen(), "1 of 3 is not enough");
        session.voteSkip(ps.get(2));
        waitUntil(() -> session.state() == GameState.COUNTDOWN || session.state() == GameState.CINEMATIC, 600);
        assertEquals(GameState.COUNTDOWN, session.state(), "skipped before the intro started");
        session.stop(GameSession.StopReason.ADMIN);
        waitUntil(() -> session.state() == GameState.CLOSED, 600);
    }

    @Test
    void votesDoNotCarryOverToTheNextMatch() {
        registerTestGame();
        Arena arena = createArena("skipnext", TestGames.ID, arenaWorld, 100, 65, 100, 8);
        List<PlayerMock> ps = players(2, "Pair");
        GameSession first = start(arena, ps);
        waitForState(first, GameState.CINEMATIC, 600);
        first.voteSkip(ps.get(0));
        waitForState(first, GameState.COUNTDOWN, 40);
        first.stop(GameSession.StopReason.ADMIN);
        waitUntil(() -> first.state() == GameState.CLOSED, 600);
        waitUntil(() -> ps.stream().allMatch(p -> "world".equals(p.getWorld().getName())), 200);

        assertEquals(1, first.skipVoteCount());
        GameSession second = start(arena, ps);
        waitForState(second, GameState.LOADING, 600);
        assertEquals(0, second.skipVoteCount(), "a vote from the previous match does not carry over");
        assertFalse(second.isSkipVoteOpen() && second.skipVoteCount() > 0);
        second.stop(GameSession.StopReason.ADMIN);
        waitUntil(() -> second.state() == GameState.CLOSED, 600);
    }
}
