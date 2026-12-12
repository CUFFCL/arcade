package com.cuffcl.arcade.fx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.config.ConfigIssues;
import com.cuffcl.arcade.config.ConfigReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.Location;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.sound.AudioExperience;
import org.mockbukkit.mockbukkit.world.WorldMock;

/** The sound registry: custom vs fallback per player, config formats, priorities, routing. */
class SoundRegistryTest {

    private ServerMock server;
    private WorldMock world;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        world = server.addSimpleWorld("arena");
        PackStatus.clear();
    }

    @AfterEach
    void tearDown() {
        PackStatus.clear();
        MockBukkit.unmock();
    }

    private static SoundService load(String yaml, ConfigIssues issues, Map<String, Integer> index) {
        YamlConfiguration cfg = new YamlConfiguration();
        try {
            cfg.loadFromString(yaml);
        } catch (InvalidConfigurationException ex) {
            throw new IllegalStateException(ex);
        }
        return SoundService.load(new ConfigReader(cfg, "sounds.yml", issues), null, index);
    }

    private static SoundService load(String yaml) {
        return load(yaml, new ConfigIssues(), Map.of("blast_ball.deflect", 12, "simon_voice.cmd_jump", 9,
                "global.countdown", 4, "simon_voice.let_the_games_begin", 40));
    }

    private PlayerMock player(String name, PlayerResourcePackStatusEvent.Status status) {
        PlayerMock p = server.addPlayer(name);
        p.teleport(new Location(world, 0, 64, 0));
        if (status != null) {
            PackStatus.report(p.getUniqueId(), status);
        }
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
    void customForPlayersWithThePackFallbackForEveryoneElse() {
        SoundService sounds = load("");
        PlayerMock loaded = player("Loaded", PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED);
        PlayerMock declined = player("Declined", PlayerResourcePackStatusEvent.Status.DECLINED);
        PlayerMock failed = player("Failed", PlayerResourcePackStatusEvent.Status.FAILED_DOWNLOAD);
        PlayerMock unknown = player("Unknown", null);
        sounds.play(List.of(loaded, declined, failed, unknown), "blast.deflect");
        assertEquals(List.of("arcade:blast_ball.deflect"), heard(loaded));
        assertEquals(List.of("minecraft:entity.player.attack.strong"), heard(declined), "declined the pack");
        assertEquals(List.of("minecraft:entity.player.attack.strong"), heard(failed), "download failed");
        assertEquals(List.of("minecraft:entity.player.attack.strong"), heard(unknown), "no status: fallback");
    }

    /**
     * Real playtest: Simon had no voice with the pack loaded. A pack from server.properties is answered
     * while the client logs in, before there is a player, and Paper fires no status event for it; it
     * only records the answer on the player. That recorded answer must count.
     */
    @Test
    void aPackAnsweredWhileLoggingInCountsWithoutAnEvent() {
        SoundService sounds = load("");
        PlayerMock loaded = recorded("LoginLoaded", PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED);
        PlayerMock declined = recorded("LoginDeclined", PlayerResourcePackStatusEvent.Status.DECLINED);
        sounds.play(List.of(loaded, declined), "voice.cmd_jump");
        assertEquals(List.of("arcade:simon_voice.cmd_jump"), heard(loaded), "the pack's voice, no event needed");
        assertEquals(1, heard(declined).size());
        assertTrue(heard(declined).get(0).startsWith("minecraft:"), "declined at login: the vanilla fallback");
        // an event, when there is one, still wins
        PackStatus.report(loaded.getUniqueId(), PlayerResourcePackStatusEvent.Status.DECLINED);
        assertEquals(PackStatus.State.FAILED, PackStatus.of(loaded));
    }

    /** A player whose pack answer Paper recorded without firing an event (a pack sent during login). */
    private PlayerMock recorded(String name, PlayerResourcePackStatusEvent.Status status) {
        PlayerMock p = new PlayerMock(server, name) {
            @Override
            public PlayerResourcePackStatusEvent.Status getResourcePackStatus() {
                return status;
            }
        };
        server.addPlayer(p);
        p.teleport(new Location(world, 0, 64, 0));
        return p;
    }

    @Test
    void customSoundsCanBeSwitchedOffOrForced() {
        PlayerMock loaded = player("L", PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED);
        PlayerMock unknown = player("U", null);
        load("custom-sounds:\n  enabled: false\n").play(List.of(loaded), "blast.deflect");
        assertEquals(List.of("minecraft:entity.player.attack.strong"), heard(loaded), "master switch off");
        load("custom-sounds:\n  detection: ALWAYS\n").play(List.of(unknown), "blast.deflect");
        assertEquals(List.of("arcade:blast_ball.deflect"), heard(unknown), "pack forced by the server");
        PlayerMock never = player("N", PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED);
        load("custom-sounds:\n  detection: NEVER\n").play(List.of(never), "blast.deflect");
        assertEquals(List.of("minecraft:entity.player.attack.strong"), heard(never));
    }

    @Test
    void customKeysMissingFromThePackFallBackInsteadOfSilence() {
        SoundService sounds = load("sounds:\n  blast:\n    deflect:\n      sound: arcade:blast_ball.not_there\n"
                + "      fallback: minecraft:block.anvil.land\n");
        PlayerMock loaded = player("L", PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED);
        sounds.play(loaded, "blast.deflect");
        assertEquals(List.of("minecraft:block.anvil.land"), heard(loaded));
        assertEquals(SoundService.Availability.MISSING, sounds.availability("blast.deflect"));
        assertEquals(SoundService.Availability.CUSTOM_AVAILABLE, sounds.availability("voice.cmd_jump"));
        assertEquals(SoundService.Availability.FALLBACK_ONLY, sounds.availability("ui.click"));
    }

    @Test
    void earlierSoundsYmlFormatIsStillRespected() {
        String old = "resource-pack:\n  enabled: true\nsounds:\n  countdown:\n    tick:\n"
                + "      sound: minecraft:block.note_block.bell\n      pitch: 1.5\n"
                + "      pack: arcade:arcade.countdown\n      critical: false\n";
        SoundService sounds = load(old);
        SoundCue cue = sounds.cue("countdown.tick");
        assertEquals("minecraft:block.note_block.bell", cue.fallback().asString(), "old 'sound' = vanilla sound");
        assertEquals(1.5f, cue.pitch(), 1.0E-6, "old 'pitch' = fallback pitch");
        assertEquals("arcade:arcade.countdown", cue.packSound().asString(), "old pack key kept (aliased in the pack)");
        assertEquals(SoundCue.Priority.IMPORTANT, cue.priority(), "critical: false");
        PlayerMock unknown = player("Old", null);
        assertTrue(sounds.hasPack(unknown), "the old resource-pack flag means the server serves the pack");
        PlayerMock declined = player("Decl", PlayerResourcePackStatusEvent.Status.DECLINED);
        assertFalse(sounds.hasPack(declined), "but a player who declined still gets fallbacks");
    }

    @Test
    void newFormatParsesEverything() {
        String yaml = "sounds:\n  blast:\n    deflect:\n      sound: arcade:blast_ball.deflect\n"
                + "      fallback: minecraft:block.anvil.land\n      volume: 0.7\n      pitch: 1.1\n"
                + "      fallback-pitch: 0.9\n      priority: COSMETIC\n      positional: false\n"
                + "      variants: [arcade:blast_ball.deflect_b]\n      delay-ticks: 3\n";
        SoundCue cue = load(yaml).cue("blast.deflect");
        assertEquals("minecraft:block.anvil.land", cue.fallback().asString());
        assertEquals("arcade:blast_ball.deflect", cue.packSound().asString());
        assertEquals(0.7f, cue.volume(), 1.0E-6);
        assertEquals(1.1f, cue.packPitch(), 1.0E-6);
        assertEquals(0.9f, cue.pitch(), 1.0E-6);
        assertEquals(SoundCue.Priority.COSMETIC, cue.priority());
        assertFalse(cue.positional());
        assertEquals(1, cue.variants().size());
        assertEquals(3, cue.delayTicks());
    }

    @Test
    void invalidEntriesAreReportedAndKeepTheirDefaults() {
        ConfigIssues issues = new ConfigIssues();
        SoundService sounds = load("sounds:\n  blast:\n    deflect:\n      sound: 'Not A Key!'\n"
                + "      fallback: 'also bad'\n", issues, Map.of());
        assertFalse(issues.isEmpty(), "bad keys are reported");
        assertEquals("minecraft:entity.player.attack.strong", sounds.cue("blast.deflect").fallback().asString());
    }

    @Test
    void disabledCuesAreSilent() {
        SoundService sounds = load("sounds:\n  blast:\n    deflect:\n      enabled: false\n");
        PlayerMock p = player("P", PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED);
        sounds.play(p, "blast.deflect");
        assertTrue(heard(p).isEmpty());
        assertEquals(0, sounds.duration("blast.deflect"));
    }

    @Test
    void prioritiesFollowTheSoundToggleAndLowEffects() {
        SoundService sounds = load("");
        PlayerMock muted = player("Muted", null);
        PlayerMock low = player("Low", null);
        sounds.cosmeticFilter(p -> p != muted);
        sounds.lowEffectsFilter(p -> p == low);
        sounds.play(List.of(muted, low), "blast.deflect");       // CRITICAL
        sounds.play(List.of(muted, low), "blast.speed_up");      // IMPORTANT
        sounds.play(List.of(muted, low), "simon.type");          // COSMETIC
        assertEquals(1, heard(muted).size(), "sounds off: critical only");
        assertEquals(2, heard(low).size(), "LOW effects: critical and important");
    }

    @Test
    void positionalSoundsOnlyReachPlayersInEarshot() {
        SoundService sounds = load("");
        PlayerMock near = player("Near", null);
        PlayerMock far = player("Far", null);
        far.teleport(new Location(world, 200, 64, 0));
        sounds.playAt(List.of(near, far), "meteor.impact", new Location(world, 4, 64, 0));
        assertEquals(1, heard(near).size());
        assertTrue(heard(far).isEmpty(), "200 blocks away: not sent at all");
    }

    @Test
    void variantsAndDelaysAreHonoured() {
        SoundService sounds = load("custom-sounds:\n  detection: ALWAYS\nsounds:\n  blast:\n    deflect:\n"
                + "      variants: [arcade:blast_ball.deflect_b, arcade:blast_ball.deflect_c]\n      delay-ticks: 5\n");
        List<Long> delays = new ArrayList<>();
        List<Runnable> pending = new ArrayList<>();
        sounds.scheduler((delay, task) -> {
            delays.add(delay);
            pending.add(task);
        });
        PlayerMock p = player("V", null);
        // one play per tick: the mixer lets the same cue through only twice in one tick
        long[] tick = {0};
        sounds.clock(() -> tick[0]);
        for (int i = 0; i < 30; i++) {
            tick[0] = i;
            sounds.play(p, "blast.deflect");
        }
        assertTrue(heard(p).isEmpty(), "nothing before the delay");
        pending.forEach(Runnable::run);
        assertEquals(List.of(5L), delays.subList(0, 1));
        assertTrue(heard(p).stream().allMatch(k -> k.startsWith("arcade:blast_ball.deflect")));
        assertTrue(heard(p).stream().distinct().count() >= 2, "random variants are used");
    }

    @Test
    void lengthsComeFromThePackIndex() {
        SoundService sounds = load("custom-sounds:\n  detection: ALWAYS\n");
        assertEquals(40, sounds.duration("voice.let_the_games_begin"), "real clip length from sound-index.json");
        SoundService off = load("custom-sounds:\n  enabled: false\n");
        assertTrue(off.duration("voice.let_the_games_begin") <= 12, "vanilla fallbacks are short");
    }

    @Test
    void unknownIdsDoNothing() {
        SoundService sounds = load("");
        PlayerMock p = player("X", null);
        sounds.play(p, "no.such.sound");
        assertTrue(heard(p).isEmpty());
        assertNull(sounds.preview(p, "no.such.sound", true, null, null));
    }

    @Test
    void everyBuiltInCueHasAFallbackAndCustomKeysUseTheirGameFolder() {
        for (Map.Entry<String, SoundCue> e : SoundIds.defaults().entrySet()) {
            assertTrue(e.getValue().fallback().namespace().equals("minecraft"), e.getKey() + " needs a vanilla fallback");
            if (e.getValue().packSound() != null) {
                String folder = e.getValue().packSound().value().split("\\.")[0];
                assertTrue(List.of("global", "hot_potato", "blast_ball", "pulse_tiles", "hexfall", "beacon_blitz",
                        "core_collapse", "meteor_panic", "simon_says", "simon_voice", "void_gaze", "rift_run",
                        "time_bomb")
                        .contains(folder), e.getKey() + " -> " + folder);
            }
        }
    }
}
