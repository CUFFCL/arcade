package com.cuffcl.arcade.arena.setup;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.arena.ArenaDraft;
import com.cuffcl.arcade.game.GameDefinition;
import com.cuffcl.arcade.game.games.BuiltinGames;
import com.cuffcl.arcade.game.games.beaconblitz.BeaconBlitzGame;
import com.cuffcl.arcade.game.games.pulsetiles.PulseTilesGame;
import com.cuffcl.arcade.support.ArcadeTestBase;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.Test;

/** Wizard actions explain problems immediately instead of only in the final checklist. */
class SetupSessionTest extends ArcadeTestBase {

    private static GameDefinition def(String id) {
        return BuiltinGames.definitions().stream().filter(d -> d.id().equals(id)).findFirst().orElseThrow();
    }

    private SetupSession session(String game) {
        return new SetupSession(UUID.randomUUID(), def(game), new ArenaDraft("t1", game), false);
    }

    private Location at(World world, double x, double y, double z) {
        return new Location(world, x, y, z);
    }

    /** Records centre and bounds; leaves the session on the spectator step. */
    private SetupSession withBounds(String game) {
        SetupSession s = session(game);
        assertEquals("set", s.setPoint(at(arenaWorld, 0.5, 65, 0.5)));
        s.next();
        s.pos1(at(arenaWorld, -20, 60, -20));
        s.pos2(at(arenaWorld, 20, 80, 20));
        assertEquals("set", s.saveSelection());
        s.next();
        return s;
    }

    @Test
    void oversizedRegionIsRefusedRightAway() {
        SetupSession s = session(BeaconBlitzGame.ID);
        s.setPoint(at(arenaWorld, 0.5, 65, 0.5));
        s.next();
        s.pos1(at(arenaWorld, -200, 60, 0));
        s.pos2(at(arenaWorld, 200, 80, 10));
        assertEquals("too-large", s.saveSelection());
        assertNull(s.draft().bounds());
        s.pos2(at(arenaWorld, -198, 61, 1));
        assertEquals("too-small", s.saveSelection());
    }

    @Test
    void spectatorSpawnFarFromTheRegionIsRefused() {
        SetupSession s = withBounds(BeaconBlitzGame.ID);
        assertEquals("spectator-far", s.setPoint(at(arenaWorld, 300.5, 70, 0.5)));
        assertNull(s.draft().spectator());
        assertEquals("set", s.setPoint(at(arenaWorld, 0.5, 90, -30.5)));
        assertNotNull(s.draft().spectator());
    }

    @Test
    void pointsAndSelectionsInAnotherWorldAreRefused() {
        SetupSession s = withBounds(BeaconBlitzGame.ID);
        assertEquals("other-world", s.setPoint(at(home, 0.5, 70, 0.5)));
        s.setPoint(at(arenaWorld, 0.5, 70, -10.5));
        s.next();
        assertEquals("other-world", s.setPoint(at(home, 3.5, 66, 3.5)));
        assertEquals("added", s.setPoint(at(arenaWorld, 3.5, 66, 3.5)));
    }

    @Test
    void tileRegionsOutsideThePlayableRegionAreRefused() {
        SetupSession s = withBounds(PulseTilesGame.ID);
        s.setPoint(at(arenaWorld, 0.5, 70, -10.5));
        s.next();
        assertTrue(s.current().title().startsWith("RED"), s.current().title());
        s.pos1(at(arenaWorld, 15, 64, 15));
        s.pos2(at(arenaWorld, 25, 64, 25));
        assertEquals("outside-bounds", s.saveSelection());
        s.pos2(at(arenaWorld, 19, 64, 19));
        assertEquals("added", s.saveSelection());
    }

    @Test
    void numericStepsEnforceTheirRange() {
        SetupSession s = withBounds(BeaconBlitzGame.ID);
        while (!s.isLast()) {
            s.next();
        }
        assertEquals("capture-radius", s.current().key());
        assertEquals("out-of-range", s.setNumber(99));
        // "/minigame setup value NaN" parses; NaN fails every comparison and must not slip through
        assertEquals("out-of-range", s.setNumber(Double.NaN));
        assertEquals("out-of-range", s.setNumber(Double.POSITIVE_INFINITY));
        assertEquals("out-of-range", s.setNumber(Double.NEGATIVE_INFINITY));
        assertNull(s.draft().options().get("capture-radius"));
        assertEquals("set", s.setNumber(4));
        assertEquals(4.0, s.draft().options().get("capture-radius"));
    }
}
