package com.cuffcl.arcade.game.games.pulsetiles;

import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.game.ColorZone;
import com.cuffcl.arcade.scheduler.EventScheduler;
import com.cuffcl.arcade.session.GameSession;
import com.cuffcl.arcade.session.SessionOptions;
import com.cuffcl.arcade.state.GameState;
import com.cuffcl.arcade.support.ArcadeTestBase;
import com.cuffcl.arcade.support.GameArenas;
import com.cuffcl.arcade.util.Cuboid;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.TextDisplay;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Final Pulse starts at a fixed time, whatever the round is doing: it must never cost anyone the floor. */
class PulseOvertimeTest extends ArcadeTestBase {

    private final List<PlayerMock> players = new ArrayList<>();

    private GameSession match(int count, boolean test) {
        Arena arena = GameArenas.build("pulse_tiles", arenaWorld, 300, 64, 300);
        core.arenas().put(arena);
        EventScheduler.StartResult result = plugin.scheduler().startNow("pulse_tiles", arena.id(), new SessionOptions(test, 3, "test"));
        assertTrue(result.ok(), result.errorKey());
        for (int i = 0; i < count; i++) {
            PlayerMock p = server.addPlayer("Pulse" + i);
            p.teleport(homeSpot(20.5 + i, 64, 20.5));
            players.add(p);
            result.session().join(p);
        }
        waitForState(result.session(), GameState.RUNNING, 1500);
        return result.session();
    }

    private void waitForPhase(PulseTilesGame game, String phase) {
        waitUntil(() -> phase.equals(game.phaseName()), 400);
    }

    private void everyoneOn(PulseTilesGame game, ColorZone colour) {
        Cuboid c = game.tilesOf(colour).get(0);
        for (PlayerMock p : players) {
            if (p.getWorld().equals(arenaWorld)) {
                p.teleport(new Location(arenaWorld, c.minX() + 0.5, c.maxY() + 1, c.minZ() + 0.5));
            }
        }
    }

    private boolean solid(Cuboid c) {
        return !arenaWorld.getBlockAt(c.minX(), c.maxY(), c.minZ()).getType().isAir();
    }

    @Test
    void colourLabelsFloatAboveTheHeadOfAPlayerOnTheTile() {
        GameSession session = match(3, false);
        PulseTilesGame game = (PulseTilesGame) session.game();
        Cuboid tile = game.tilesOf(game.availableColours().get(0)).get(0);
        double eyes = tile.maxY() + 1 + 1.62;
        List<TextDisplay> labels = new ArrayList<>(arenaWorld.getEntitiesByClass(TextDisplay.class));
        assertFalse(labels.isEmpty(), "the labels are there");
        for (TextDisplay label : labels) {
            assertTrue(label.getLocation().getY() > eyes + 0.8, "a label at " + label.getLocation().getY() + " would cover the view");
        }
        session.stop(GameSession.StopReason.ADMIN);
    }

    @Test
    void theCalledColourAlwaysStays() {
        List<ColorZone> all = List.of(ColorZone.values());
        Random random = new Random(7);
        for (ColorZone called : all) {
            for (int i = 0; i < 50; i++) {
                List<ColorZone> keep = PulseRules.finalColors(all, 2, called, random);
                assertEquals(2, keep.size());
                assertTrue(keep.contains(called), called + " in " + keep);
            }
        }
    }

    @Test
    void whenOvertimeStartsDuringARevealTheCalledColourKeepsItsFloor() {
        GameSession session = match(4, false);
        PulseTilesGame game = (PulseTilesGame) session.game();
        waitForPhase(game, "REVEAL");
        ColorZone called = game.called();
        assertTrue(session.forceOvertime());
        assertTrue(game.availableColours().contains(called), "the colour players are running to stays");
        assertEquals(2, game.availableColours().size());
        everyoneOn(game, called);
        waitForPhase(game, "DROP");
        server.getScheduler().performTicks(70);
        assertTrue(solid(game.tilesOf(called).get(0)), "and holds them when the others have gone");
        session.stop(GameSession.StopReason.ADMIN);
    }

    @Test
    void whenOvertimeStartsWhileTheFloorIsDownItComesBackAtOnce() {
        GameSession session = match(4, false);
        PulseTilesGame game = (PulseTilesGame) session.game();
        waitForPhase(game, "REVEAL");
        everyoneOn(game, game.called());
        waitForPhase(game, "DROP");
        server.getScheduler().performTicks(10);
        ColorZone called = game.called();
        List<ColorZone> others = new ArrayList<>(game.availableColours());
        others.remove(called);
        assertFalse(solid(game.tilesOf(others.get(0)).get(0)), "the floor is down");

        assertTrue(session.forceOvertime());
        for (ColorZone colour : others) {
            assertTrue(solid(game.tilesOf(colour).get(0)), colour + " came back");
        }
        assertEquals("BLACKOUT", game.phaseName());
        everyoneOn(game, game.availableColours().get(0));

        waitForPhase(game, "REVEAL");
        for (ColorZone kept : game.availableColours()) {
            assertTrue(solid(game.tilesOf(kept).get(0)), kept + " can be stood on in the first final round");
        }
        session.stop(GameSession.StopReason.ADMIN);
    }

    @Test
    void aStaffTestWithOnePlayerKeepsPlayingRounds() {
        GameSession session = match(1, true);
        PulseTilesGame game = (PulseTilesGame) session.game();
        for (int round = 1; round <= 3; round++) {
            waitForPhase(game, "REVEAL");
            everyoneOn(game, game.called());
            int now = game.round();
            waitForPhase(game, "PAUSE");
            assertEquals(1, session.alivePlayers().size(), "on the right colour");
            waitUntil(() -> game.round() > now, 200);
        }
        session.stop(GameSession.StopReason.ADMIN);
    }

    @Test
    void theFloorIsBackMaterialForMaterialAfterTheMatch() {
        GameSession session = match(3, false);
        PulseTilesGame game = (PulseTilesGame) session.game();
        waitForPhase(game, "REVEAL");
        List<ColorZone> all = new ArrayList<>(game.availableColours());
        List<Material> before = new ArrayList<>();
        for (ColorZone c : all) {
            before.add(arenaWorld.getBlockAt(game.tilesOf(c).get(0).minX(), game.tilesOf(c).get(0).maxY(), game.tilesOf(c).get(0).minZ()).getType());
        }
        List<Cuboid> first = new ArrayList<>();
        for (ColorZone c : all) {
            first.add(game.tilesOf(c).get(0));
        }
        everyoneOn(game, game.called());
        waitForPhase(game, "DROP");
        session.forceOvertime();
        server.getScheduler().performTicks(100);
        session.stop(GameSession.StopReason.ADMIN);
        waitUntil(() -> session.state() == GameState.CLOSED, 600);
        // the blocks come back over a few ticks; the arena is released when they have
        String id = session.arena().id();
        waitUntil(() -> !core.arenas().isInUse(id), 200);
        for (int i = 0; i < first.size(); i++) {
            Cuboid c = first.get(i);
            assertEquals(before.get(i), arenaWorld.getBlockAt(c.minX(), c.maxY(), c.minZ()).getType(), all.get(i) + " restored");
        }
    }
}
