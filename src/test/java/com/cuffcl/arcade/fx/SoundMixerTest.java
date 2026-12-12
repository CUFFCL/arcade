package com.cuffcl.arcade.fx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.config.ConfigIssues;
import com.cuffcl.arcade.config.ConfigReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.sound.AudioExperience;
import org.mockbukkit.mockbukkit.world.WorldMock;

/** When many sounds fire at once, critical information stays clear. */
class SoundMixerTest {

    private ServerMock server;
    private WorldMock world;
    private SoundService sounds;
    private long tick = 1000;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        world = server.addSimpleWorld("arena");
        sounds = SoundService.load(new ConfigReader(new YamlConfiguration(), "sounds.yml", new ConfigIssues()), null,
                Map.of());
        sounds.clock(() -> tick);
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private PlayerMock player() {
        PlayerMock p = server.addPlayer();
        p.teleport(new Location(world, 0, 64, 0));
        return p;
    }

    private static List<String> heard(PlayerMock p) {
        List<String> out = new ArrayList<>();
        for (AudioExperience e : p.getHeardSounds()) {
            out.add(e.getSound());
        }
        return out;
    }

    @Test
    void twentyImpactsOnOneTickAreNotTwentyStackedExplosions() {
        PlayerMock p = player();
        for (int i = 0; i < 20; i++) {
            sounds.playAt(List.of(p), "meteor.impact", new Location(world, i, 64, 0));
        }
        assertEquals(2, heard(p).size(), "a critical cue plays at most twice per tick");
        tick++;
        sounds.playAt(List.of(p), "meteor.impact", new Location(world, 0, 64, 0));
        assertEquals(3, heard(p).size(), "and again on the next tick");
    }

    @Test
    void gameplayAndCosmeticCuesAreCappedPerTick() {
        PlayerMock p = player();
        for (String id : List.of("blast.speed_up", "pulse.safe", "beacon.point", "clock.fragment", "rift.pulse",
                "hex.crack")) {
            sounds.play(p, id);
        }
        assertEquals(SoundMixer.GAMEPLAY_PER_TICK, heard(p).size(), "at most four gameplay cues in one tick");
        tick += 100;
        for (String id : List.of("simon.type", "blast.deflect_ring", "loading.tick", "hex.fade")) {
            sounds.play(p, id);
        }
        assertEquals(SoundMixer.GAMEPLAY_PER_TICK + SoundMixer.COSMETIC_PER_TICK, heard(p).size());
    }

    @Test
    void simonsVoiceDucksAmbienceAndTypingTicks() {
        PlayerMock p = player();
        sounds.play(p, "simon.ambience");
        assertEquals(1, heard(p).size());
        tick++;
        sounds.play(p, "voice.prefix_simon_says");
        tick++;
        sounds.play(p, "simon.type");
        sounds.play(p, "simon.ambience");
        assertEquals(2, heard(p).size(), "typing ticks and ambience wait while Simon speaks");
        tick += 60;
        sounds.play(p, "simon.type");
        assertEquals(3, heard(p).size(), "back after his line");
    }

    @Test
    void criticalCuesAreNeverCapped() {
        PlayerMock p = player();
        for (String id : List.of("blast.speed_up", "pulse.safe", "beacon.point", "clock.fragment", "rift.pulse")) {
            sounds.play(p, id);
        }
        sounds.play(p, "blast.deflect");
        sounds.play(p, "countdown.go");
        assertTrue(heard(p).contains("minecraft:entity.player.attack.strong"), "the deflect still plays");
        assertTrue(heard(p).contains("minecraft:entity.player.levelup"), "GO still plays");
    }

    @Test
    void gameplayIsAnotherNameForImportantInConfig() throws Exception {
        YamlConfiguration cfg = new YamlConfiguration();
        cfg.loadFromString("sounds:\n  blast:\n    whoosh:\n      priority: GAMEPLAY\n");
        SoundService s = SoundService.load(new ConfigReader(cfg, "sounds.yml", new ConfigIssues()), null, Map.of());
        assertEquals(SoundCue.Priority.IMPORTANT, s.cue("blast.whoosh").priority());
    }
}
