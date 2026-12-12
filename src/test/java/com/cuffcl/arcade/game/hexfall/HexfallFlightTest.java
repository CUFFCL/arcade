package com.cuffcl.arcade.game.hexfall;

import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.game.games.hexfall.TileWarning;
import com.cuffcl.arcade.scheduler.EventScheduler;
import com.cuffcl.arcade.session.GameSession;
import com.cuffcl.arcade.session.SessionOptions;
import com.cuffcl.arcade.state.GameState;
import com.cuffcl.arcade.support.ArcadeTestBase;
import com.cuffcl.arcade.support.GameArenas;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Hexfall movement-state exploit: players could keep flying (a leftover or plugin-granted flight,
 * or the double jump's "allow flight") and hover over tiles that had already dropped.
 */
class HexfallFlightTest extends ArcadeTestBase {

    private GameSession start(List<PlayerMock> players) {
        Arena arena = GameArenas.build("hexfall", arenaWorld, 200, 80, 200);
        core.arenas().put(arena);
        EventScheduler.StartResult result = plugin.scheduler().startNow("hexfall", arena.id(),
                new SessionOptions(false, 3, "test"));
        assertTrue(result.ok(), result.errorKey());
        for (PlayerMock p : players) {
            assertEquals(GameSession.JoinOutcome.JOINED, result.session().join(p));
        }
        return result.session();
    }

    @Test
    void flightIsRemovedInTheArenaDoubleJumpWorksOnceAndOwnFlightComesBack() {
        List<PlayerMock> players = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            PlayerMock p = server.addPlayer("Hex" + i);
            p.teleport(homeSpot(5.5 + i, 64, 5.5));
            players.add(p);
        }
        PlayerMock flyer = players.get(0);
        // a rank with /fly on the main world: allowed and flying when the event starts
        flyer.setGameMode(GameMode.SURVIVAL);
        flyer.setAllowFlight(true);
        flyer.setFlying(true);

        GameSession session = start(players);
        waitForState(session, GameState.LOADING, 600);
        server.getScheduler().performTicks(2);
        assertFalse(flyer.isFlying(), "no hovering in the arena");
        // while held in place, allow-flight only protects a client in mid-air from a floating kick
        PlayerToggleFlightEvent early = new PlayerToggleFlightEvent(flyer, true);
        server.getPluginManager().callEvent(early);
        assertTrue(early.isCancelled(), "but starting to fly is refused");

        // another plugin turns flying back on (world change, /fly): the session switches it off again
        flyer.setAllowFlight(true);
        flyer.setFlying(true);
        server.getScheduler().performTicks(1);
        assertFalse(flyer.isFlying());

        waitForState(session, GameState.RUNNING, 1200);
        server.getScheduler().performTicks(1);
        // the double jump is a fresh SPACE press in the air (input packets), never "allow flight": a client
        // can never hover by toggling flight in Hexfall
        assertFalse(flyer.getAllowFlight(), "no flight ability during the match, double jump or not");
        PlayerToggleFlightEvent jump = new PlayerToggleFlightEvent(flyer, true);
        server.getPluginManager().callEvent(jump);
        assertTrue(jump.isCancelled(), "a flight toggle is refused");
        server.getScheduler().performTicks(1);
        assertFalse(flyer.isFlying());
        assertFalse(flyer.getAllowFlight());

        // in the air: SPACE held from the take-off does nothing, a new press is the one double jump
        Location ground = flyer.getLocation();
        Location air = ground.clone().add(0, 2.2, 0);
        flyer.teleport(air);
        session.game().onMove(flyer, ground, air);
        server.getScheduler().performTicks(3);
        session.game().onInput(flyer, true, false);
        session.game().onInput(flyer, false, false);
        session.game().onInput(flyer, true, false);
        assertTrue(flyer.getVelocity().getY() > 0.8, "double jump: " + flyer.getVelocity());
        flyer.setVelocity(new Vector());
        session.game().onInput(flyer, false, false);
        session.game().onInput(flyer, true, false);
        assertTrue(flyer.getVelocity().getY() < 0.1, "only one charge: " + flyer.getVelocity());
        assertFalse(flyer.getAllowFlight());

        PlayerToggleFlightEvent again = new PlayerToggleFlightEvent(flyer, true);
        server.getPluginManager().callEvent(again);
        assertTrue(again.isCancelled(), "a second toggle never becomes flight");

        // the match ends while players may be in mid-air: held winners keep allow-flight (no kick), never fly
        session.game().onFallOut(players.get(1));
        waitForState(session, GameState.FINISHING, 200);
        server.getScheduler().performTicks(2);
        assertTrue(flyer.getAllowFlight(), "a winner held over a dropped floor is not kicked for floating");
        assertFalse(flyer.isFlying());

        waitUntil(() -> session.state() == GameState.CLOSED, 1200);
        waitUntil(() -> "world".equals(flyer.getWorld().getName()), 200);
        assertTrue(flyer.getAllowFlight(), "own flight permission state restored exactly");
    }

    @Test
    void spectatorsAndEliminatedPlayersAreLeftAlone() {
        List<PlayerMock> players = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            PlayerMock p = server.addPlayer("Spec" + i);
            p.teleport(homeSpot(9.5 + i, 64, 9.5));
            players.add(p);
        }
        GameSession session = start(players);
        waitForState(session, GameState.RUNNING, 1500);
        PlayerMock out = players.get(2);
        session.game().onFallOut(out);
        waitUntil(() -> !session.isAlive(out.getUniqueId()), 200);
        server.getScheduler().performTicks(5);
        assertEquals(GameMode.SPECTATOR, out.getGameMode(), "eliminated players spectate");
        PlayerToggleFlightEvent toggle = new PlayerToggleFlightEvent(out, true);
        server.getPluginManager().callEvent(toggle);
        assertFalse(toggle.isCancelled(), "spectator flight is not a game input");
        session.stop(GameSession.StopReason.ADMIN);
        waitUntil(() -> session.state() == GameState.CLOSED, 600);
    }

    @Test
    void everyCrackDelayShowsTheWarningStagesInOrder() {
        for (int delay = 1; delay <= 40; delay++) {
            TileWarning.Stage last = TileWarning.Stage.CRACK;
            boolean flashed = false;
            boolean faded = false;
            for (long age = 0; age <= delay; age++) {
                TileWarning.Stage s = TileWarning.stage(age, delay);
                assertTrue(s.ordinal() >= last.ordinal(), "stages never go back (delay " + delay + ")");
                flashed |= s == TileWarning.Stage.FLASH;
                faded |= s == TileWarning.Stage.FADE;
                last = s;
            }
            assertEquals(TileWarning.Stage.DROP, TileWarning.stage(delay, delay));
            assertEquals(TileWarning.Stage.CRACK, TileWarning.stage(0, delay));
            if (delay >= 5) {
                assertTrue(flashed && faded, "flash and fade are both visible at delay " + delay);
            }
        }
    }

    /**
     * Real client, real match: an eliminated player became a spectator and then lost flight again, so
     * they fell through the void for the rest of the match instead of flying around to watch.
     */
    @Test
    void anEliminatedPlayerCanFlyAsASpectator() {
        Arena arena = GameArenas.build("hexfall", arenaWorld, 600, 80, 200);
        core.arenas().put(arena);
        List<PlayerMock> players = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            PlayerMock p = server.addPlayer("Spec" + i);
            p.teleport(homeSpot(5.5 + i, 64, 5.5));
            players.add(p);
        }
        EventScheduler.StartResult result = plugin.scheduler().startNow("hexfall", arena.id(),
                new SessionOptions(false, 3, "test"));
        assertTrue(result.ok(), result.errorKey());
        players.forEach(p -> assertEquals(GameSession.JoinOutcome.JOINED, result.session().join(p)));
        GameSession session = result.session();
        waitForState(session, GameState.RUNNING, 1500);
        server.getScheduler().performTicks(45);
        PlayerMock out = players.get(0);
        out.teleport(new Location(arenaWorld, 600.5, arena.voidLevel() - 2, 200.5));
        server.getScheduler().performTicks(15);
        assertEquals(GameMode.SPECTATOR, out.getGameMode());
        assertTrue(out.getAllowFlight(), "a spectator keeps flight");
        session.stop(GameSession.StopReason.ADMIN);
        waitUntil(() -> session.state() == GameState.CLOSED, 600);
    }
}
