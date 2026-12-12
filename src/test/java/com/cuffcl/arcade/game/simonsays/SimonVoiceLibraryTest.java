package com.cuffcl.arcade.game.simonsays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.fx.SoundCue;
import com.cuffcl.arcade.fx.SoundIds;
import com.cuffcl.arcade.game.ColorZone;
import com.cuffcl.arcade.game.games.simonsays.challenge.Capability;
import com.cuffcl.arcade.game.games.simonsays.challenge.GenContext;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonChallenge;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonChallengeGenerator;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonPhase;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonVoiceLibrary;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * Simon's voice library: every line exists as a cue, the pack's line list matches the code, and what
 * Simon says is exactly what the screen shows for every command the game can make.
 */
class SimonVoiceLibraryTest {

    private static final Path EXPORT = Path.of("resourcepack/simon-voice-lines.json");

    static String exportJson() {
        JsonObject root = new JsonObject();
        root.addProperty("format", 1);
        root.addProperty("comment", "Generated from SimonVoiceLibrary (SIMON_VOICE_WRITE=1 gradle test --tests *SimonVoiceLibraryTest). "
                + "Every line must have resourcepack/assets/arcade/sounds/simon_voice/<line>.ogg.");
        JsonObject lines = new JsonObject();
        for (Map.Entry<String, String> e : SimonVoiceLibrary.lines().entrySet()) {
            lines.addProperty(e.getKey(), e.getValue());
        }
        root.add("lines", lines);
        return new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(root) + "\n";
    }

    @Test
    void thePacksLineListMatchesTheCode() throws IOException {
        String expected = exportJson();
        Path file = Path.of(System.getProperty("user.dir")).resolve(EXPORT);
        if ("1".equals(System.getenv("SIMON_VOICE_WRITE"))) {
            Files.writeString(file, expected, StandardCharsets.UTF_8);
        }
        assertTrue(Files.exists(file), "missing " + EXPORT + ": run SIMON_VOICE_WRITE=1 gradle test --tests *SimonVoiceLibraryTest");
        assertEquals(expected, Files.readString(file, StandardCharsets.UTF_8).replace("\r\n", "\n"),
                EXPORT + " is out of date: run SIMON_VOICE_WRITE=1 gradle test --tests *SimonVoiceLibraryTest, then generate the clips");
    }

    @Test
    void everyLineIsAFullVolumeVoiceCueWithAPackSound() {
        Map<String, SoundCue> cues = SoundIds.defaults();
        for (String token : SimonVoiceLibrary.lines().keySet()) {
            SoundCue cue = cues.get("voice." + token);
            assertNotNull(cue, token);
            assertNotNull(cue.packSound(), token);
            assertEquals("arcade:simon_voice." + token, cue.packSound().asString());
            assertEquals(1.0f, cue.volume(), token + " is heard at full volume");
            assertEquals(SoundCue.Priority.CRITICAL, cue.priority(), token + " is never dropped by the mixer");
        }
    }

    @Test
    void whatSimonSaysIsWhatTheScreenShows() {
        int checked = 0;
        int spokenFakes = 0;
        List<ColorZone> colors = List.of(ColorZone.values());
        for (long seed = 0; seed < 60; seed++) {
            SimonChallengeGenerator generator = new SimonChallengeGenerator(seed);
            Random flags = new Random(seed);
            for (SimonPhase phase : SimonPhase.values()) {
                for (int i = 0; i < 40; i++) {
                    GenContext ctx = new GenContext(phase, EnumSet.allOf(Capability.class), colors,
                            ColorZone.values()[flags.nextInt(colors.size())], 1 + flags.nextInt(9), flags.nextInt(4) == 0,
                            flags.nextInt(6) == 0, 60, 2 + flags.nextInt(30));
                    SimonChallenge c = generator.next(ctx);
                    String said = SimonVoiceLibrary.spokenText(c.voiceTokens());
                    String shown = SimonVoiceLibrary.spoken(c.prefix()) ? c.fullText() : c.command();
                    assertEquals(SimonVoiceLibrary.normalize(shown), SimonVoiceLibrary.normalize(said),
                            "shown '" + c.fullText() + "', said '" + said + "'");
                    if (c.real()) {
                        assertEquals(SimonVoiceLibrary.REAL_PREFIX, c.voiceTokens().get(0), "a real command starts with Simon says");
                    } else {
                        assertTrue(!c.voiceTokens().contains(SimonVoiceLibrary.REAL_PREFIX), "a fake never says Simon says");
                        spokenFakes += SimonVoiceLibrary.spoken(c.prefix()) ? 1 : 0;
                    }
                    checked++;
                }
            }
        }
        assertTrue(checked > 10_000 && spokenFakes > 500, checked + " commands, " + spokenFakes + " spoken fakes");
    }

    @Test
    void everyFakePrefixIsSpokenAsWrittenExceptDigitLookAlikes() {
        for (int level = 1; level <= 5; level++) {
            for (String prefix : SimonChallengeGenerator.decoyPrefixes(level)) {
                boolean digits = prefix.chars().anyMatch(Character::isDigit);
                // spelled look-alikes sound exactly like the real prefix too, so they are not spoken either
                boolean soundsReal = digits || prefix.equals("SIMONSAYS") || prefix.equals("SIMON SAYZ");
                assertEquals(!prefix.isEmpty() && !soundsReal, SimonVoiceLibrary.spoken(prefix), prefix);
            }
        }
        assertTrue(SimonVoiceLibrary.spoken("SIMON SAYS"));
    }

    @Test
    void theRequiredAnnouncementsExist() {
        for (String token : List.of("let_the_games_begin", "easy", "normal", "hard", "nightmare", "final_round",
                "correct", "wrong", "too_slow", "eliminated", "get_ready", "you_win", "prefix_simon_says",
                "cmd_freeze", "cmd_move", "cmd_jump", "cmd_sneak", "cmd_sprint", "cmd_look_up", "cmd_look_down",
                "cmd_turn_around", "cmd_stand_on_red", "cmd_stand_on_blue", "cmd_remember_red")) {
            assertTrue(SimonVoiceLibrary.has(token), token);
        }
    }
}
