package com.cuffcl.arcade.arena;

import com.cuffcl.arcade.game.ColorZone;
import com.cuffcl.arcade.game.GameDefinition;
import com.cuffcl.arcade.game.games.BuiltinGames;
import com.cuffcl.arcade.game.games.beaconblitz.BeaconBlitzGame;
import com.cuffcl.arcade.game.games.hotpotato.HotPotatoGame;
import com.cuffcl.arcade.game.games.pulsetiles.PulseTilesGame;
import com.cuffcl.arcade.util.Cuboid;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArenaValidationTest {

    private static GameDefinition def(String id) {
        return BuiltinGames.definitions().stream().filter(d -> d.id().equals(id)).findFirst().orElseThrow();
    }

    private static ArenaDraft base(String game) {
        ArenaDraft d = new ArenaDraft("a1", game);
        d.worldName("arcade");
        d.center(new ArenaPoint(0.5, 64, 0.5, 0, 0));
        d.bounds(new Cuboid(-20, 60, -20, 20, 80, 20));
        d.spectator(new ArenaPoint(0.5, 75, 0.5, 0, 0));
        return d;
    }

    private static ValidationReport validate(ArenaDraft d) {
        return ArenaValidator.validateStructure(d, def(d.gameId()).requirements());
    }

    @Test
    void completeHotPotatoArenaIsValid() {
        ValidationReport r = validate(base(HotPotatoGame.ID));
        assertTrue(r.isValid(), r.failures().toString());
    }

    @Test
    void missingBaseDataIsExplained() {
        ArenaDraft d = new ArenaDraft("a2", HotPotatoGame.ID);
        ValidationReport r = validate(d);
        assertFalse(r.isValid());
        List<String> labels = r.failures().stream().map(ValidationReport.Check::label).toList();
        assertTrue(labels.contains("center configured"));
        assertTrue(labels.contains("playable region configured"));
        assertTrue(labels.contains("spectator spawn configured"));
        assertTrue(r.failures().get(0).detail().length() > 10, "failures explain what to do");
    }

    @Test
    void centerOutsideBoundsFails() {
        ArenaDraft d = base(HotPotatoGame.ID);
        d.center(new ArenaPoint(100, 64, 0, 0, 0));
        assertFalse(validate(d).isValid());
    }

    @Test
    void tooLargeRegionFails() {
        ArenaDraft d = base(HotPotatoGame.ID);
        d.bounds(new Cuboid(-400, 0, -400, 400, 100, 400));
        assertFalse(validate(d).isValid());
    }

    @Test
    void beaconBlitzNeedsThreeBeaconsInsideBounds() {
        ArenaDraft d = base(BeaconBlitzGame.ID);
        d.points("beacons").add(new ArenaPoint(5, 64, 5, 0, 0));
        d.points("beacons").add(new ArenaPoint(-5, 64, 5, 0, 0));
        assertFalse(validate(d).isValid());
        d.points("beacons").add(new ArenaPoint(0, 64, -5, 0, 0));
        assertTrue(validate(d).isValid());
        d.points("beacons").add(new ArenaPoint(500, 64, -5, 0, 0));
        ValidationReport r = validate(d);
        assertFalse(r.isValid());
        assertTrue(r.failures().get(0).detail().contains("outside"));
    }

    @Test
    void pulseTilesNeedsThreeColours() {
        ArenaDraft d = base(PulseTilesGame.ID);
        d.regions(ColorZone.RED.tileKey()).add(new Cuboid(1, 63, 1, 3, 63, 3));
        d.regions(ColorZone.BLUE.tileKey()).add(new Cuboid(5, 63, 1, 7, 63, 3));
        assertFalse(validate(d).isValid());
        d.regions(ColorZone.GREEN.tileKey()).add(new Cuboid(9, 63, 1, 11, 63, 3));
        assertTrue(validate(d).isValid());
    }

    @Test
    void everyGameDeclaresValidatableRequirements() {
        for (GameDefinition def : BuiltinGames.definitions()) {
            ValidationReport r = ArenaValidator.validateStructure(new ArenaDraft("x", def.id()), def.requirements());
            assertFalse(r.isValid(), def.id() + " must reject an empty arena");
        }
        assertEquals(11, BuiltinGames.definitions().size());
    }

    @Test
    void arenaSerialisationRoundTrip() {
        ArenaDraft d = base(BeaconBlitzGame.ID);
        d.points("beacons").add(new ArenaPoint(5, 64, 5, 90, 0));
        d.regions("extra").add(new Cuboid(1, 2, 3, 4, 5, 6));
        d.options().put("capture-radius", 4.5);
        d.enabled(true);
        Arena arena = d.build().orElseThrow();
        String yaml = ArenaManager.serialize(List.of(arena));
        YamlConfiguration cfg = new YamlConfiguration();
        try {
            cfg.loadFromString(yaml);
        } catch (InvalidConfigurationException ex) {
            throw new AssertionError(ex);
        }
        Arena back = ArenaManager.parse("a1", cfg.getConfigurationSection("arenas.a1"));
        assertEquals(arena, back);
    }

    @Test
    void cloneTranslatesEverything() {
        ArenaDraft d = base(BeaconBlitzGame.ID);
        d.points("beacons").add(new ArenaPoint(5, 64, 5, 0, 0));
        ArenaDraft c = d.cloneTranslated("a1copy", 100, 0, -50, null);
        assertEquals(100.5, c.center().x(), 1.0E-9);
        assertEquals(-49.5, c.center().z(), 1.0E-9);
        assertEquals(105, c.points("beacons").get(0).x(), 1.0E-9);
        assertEquals(80, c.bounds().minX());
        assertFalse(c.enabled(), "clones start disabled");
    }

    @Test
    void restoreJournalRoundTrip() {
        ArenaRestoreJournal.RegionEncoder enc = new ArenaRestoreJournal.RegionEncoder(new Cuboid(0, 0, 0, 2, 1, 1));
        String[] blocks = {"stone", "stone", "air", "air", "air", "dirt", "stone", "stone", "stone", "air", "air", "air"};
        for (String b : blocks) {
            enc.accept("minecraft:" + b);
        }
        ArenaRestoreJournal.RegionSnapshot snap = enc.finish();
        ArenaRestoreJournal.Entry entry = new ArenaRestoreJournal.Entry("a", "w", List.of(snap));
        ArenaRestoreJournal.Entry back = ArenaRestoreJournal.decode(ArenaRestoreJournal.encode(entry));
        List<String> seen = new ArrayList<>();
        back.regions().get(0).forEach((x, y, z, data) -> seen.add(x + "," + y + "," + z + "=" + data));
        assertEquals(12, seen.size());
        assertEquals("0,0,0=minecraft:stone", seen.get(0));
        assertEquals("2,0,1=minecraft:dirt", seen.get(5));
        assertEquals("2,1,1=minecraft:air", seen.get(11));
    }
}
