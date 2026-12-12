package com.cuffcl.arcade.game.pulsetiles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.game.games.pulsetiles.PulseTilesGame;
import com.cuffcl.arcade.scheduler.EventScheduler;
import com.cuffcl.arcade.session.GameSession;
import com.cuffcl.arcade.session.SessionOptions;
import com.cuffcl.arcade.state.GameState;
import com.cuffcl.arcade.support.ArcadeTestBase;
import com.cuffcl.arcade.support.GameArenas;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

/**
 * An arena from an older map (Prism Lab 03 once had five colours) still plays, so nothing told the server that
 * the other colours never appear. A real server kept the old arena after a new schematic was made.
 */
class PulseColourWarningTest extends ArcadeTestBase {

    @Test
    void anArenaWithFewerColoursSaysSoOnce() {
        PulseTilesGame.forgetColourWarnings();
        List<String> warnings = new ArrayList<>();
        Handler handler = new Handler() {
            @Override
            public void publish(LogRecord record) {
                if (record.getMessage().contains("Pulse Tiles arena")) {
                    warnings.add(record.getMessage());
                }
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        };
        Logger logger = Logger.getLogger("Arcade");
        logger.addHandler(handler);
        try {
            Arena arena = GameArenas.build("pulse_tiles", arenaWorld, 1000, 80, 200);
            core.arenas().put(arena);
            for (int match = 0; match < 2; match++) {
                List<PlayerMock> players = new ArrayList<>();
                for (int i = 0; i < 2; i++) {
                    PlayerMock p = server.addPlayer("Col" + match + "x" + i);
                    p.teleport(homeSpot(5.5 + i, 64, 5.5));
                    players.add(p);
                }
                EventScheduler.StartResult result = plugin.scheduler().startNow("pulse_tiles", arena.id(),
                        new SessionOptions(false, 3, "test"));
                assertTrue(result.ok(), result.errorKey());
                GameSession session = result.session();
                players.forEach(session::join);
                waitForState(session, GameState.LOADING, 1500);
                session.stop(GameSession.StopReason.ADMIN);
                waitUntil(() -> session.state() == GameState.CLOSED, 600);
            }
        } finally {
            logger.removeHandler(handler);
        }
        assertEquals(1, warnings.size(), warnings.toString());
        assertTrue(warnings.get(0).contains("missing"), warnings.get(0));
    }
}
