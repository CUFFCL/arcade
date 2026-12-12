package com.cuffcl.arcade.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.cinematic.CinematicPreference;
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

/**
 * Playtest: intros were skipped automatically because "you already saw this one" (the old FIRST
 * preference, the default). Every match plays its intro for everyone; only a skip vote skips it.
 */
class IntroEveryMatchTest extends ArcadeTestBase {

    private GameSession start(Arena arena, List<PlayerMock> players) {
        // a non-test session: the "seen" bookkeeping of real matches applies
        EventScheduler.StartResult result = plugin.scheduler().startNow(TestGames.ID, arena.id(),
                new SessionOptions(false, 5, "manual"));
        assertTrue(result.ok(), "event should start: " + result.errorKey());
        for (PlayerMock p : players) {
            assertEquals(GameSession.JoinOutcome.JOINED, result.session().join(p));
        }
        return result.session();
    }

    @Test
    void theIntroPlaysEveryMatchWhateverWasSeenOrChosenBefore() {
        registerTestGame();
        Arena arena = createArena("intro_every", TestGames.ID, arenaWorld, 100, 65, 100, 8);
        List<PlayerMock> ps = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            PlayerMock p = server.addPlayer("Again" + i);
            p.teleport(homeSpot(i * 3 + 0.5, 64, 0.5));
            ps.add(p);
        }
        // a player who chose OFF and one on FIRST who has "seen" this game: neither skips the intro
        core.profiles().get(ps.get(0)).cinematics = CinematicPreference.OFF;
        core.profiles().get(ps.get(1)).cinematics = CinematicPreference.FIRST;
        core.profiles().get(ps.get(1)).cinematicsSeen.add(TestGames.ID);
        for (int match = 1; match <= 3; match++) {
            GameSession session = start(arena, ps);
            waitUntil(() -> session.state() == GameState.CINEMATIC || session.state() == GameState.COUNTDOWN, 900);
            assertEquals(GameState.CINEMATIC, session.state(), "match " + match + ": the intro plays");
            session.stop(GameSession.StopReason.ADMIN);
            waitUntil(() -> session.state() == GameState.CLOSED, 900);
            waitUntil(() -> "world".equals(ps.get(0).getWorld().getName()), 300);
        }
    }

    @Test
    void onlyASkipVoteSkipsIt() {
        registerTestGame();
        Arena arena = createArena("intro_vote", TestGames.ID, arenaWorld, 100, 65, 100, 8);
        List<PlayerMock> ps = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            PlayerMock p = server.addPlayer("Vote" + i);
            p.teleport(homeSpot(i * 3 + 0.5, 64, 0.5));
            ps.add(p);
        }
        GameSession session = start(arena, ps);
        waitForState(session, GameState.CINEMATIC, 900);
        session.voteSkip(ps.get(0));
        waitForState(session, GameState.COUNTDOWN, 60);
        session.stop(GameSession.StopReason.ADMIN);
        waitUntil(() -> session.state() == GameState.CLOSED, 900);
    }
}
