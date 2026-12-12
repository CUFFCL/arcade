package com.cuffcl.arcade.game.simonsays;

import com.cuffcl.arcade.config.ConfigIssues;
import com.cuffcl.arcade.config.ConfigReader;
import com.cuffcl.arcade.game.games.simonsays.SimonDifficulty;
import com.cuffcl.arcade.game.games.simonsays.SimonNarration;
import com.cuffcl.arcade.game.games.simonsays.SimonTuning;
import com.cuffcl.arcade.game.games.simonsays.SimonTypewriter;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonPhase;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Text, voice and the response timer stay in step; the timer never starts while Simon still talks. */
class SimonNarrationTest {

    private final SimonTuning tuning = SimonTuning.load(new ConfigReader(new YamlConfiguration(), "games.yml",
            new ConfigIssues()));
    /** Voice clip lengths as the bundled pack declares them. */
    private final ToIntFunction<String> clips = id -> Map.of("voice.prefix_simon_says", 16, "voice.cmd_jump", 9, "voice.cmd_sneak", 9,
            "voice.word_and", 9, "voice.cmd_stand_on_red", 12, "voice.cmd_stand_still", 12).getOrDefault(id, 9);

    private SimonNarration plan(SimonPhase phase, boolean voice) {
        return SimonNarration.plan("SIMON SAYS", "JUMP AND SNEAK", List.of("prefix_simon_says", "cmd_jump", "word_and", "cmd_sneak"), phase,
                tuning, voice, clips);
    }

    @Test
    void timerStartsOnlyAfterTheLastWordIsSpokenAndABuffer() {
        for (SimonPhase phase : SimonPhase.values()) {
            SimonNarration n = plan(phase, true);
            int prefixVoice = SimonNarration.spoken(List.of("prefix_simon_says"), clips);
            int commandVoice = SimonNarration.spoken(List.of("cmd_jump", "word_and", "cmd_sneak"), clips);
            assertTrue(n.prefixTicks() >= prefixVoice, "prefix text is shown while it is spoken");
            assertTrue(n.revealTick() >= n.commandStart() + commandVoice, "voice ends by the reveal (" + phase + ")");
            assertTrue(n.timerStart() > n.revealTick(), "a reaction buffer always follows (" + phase + ")");
            assertTrue(n.bufferTicks() >= 2, "never zero, even in the final round");
        }
    }

    @Test
    void earlyDifficultiesAreForgivingLateOnesFast() {
        assertTrue(SimonNarration.buffer(SimonPhase.ONE) > SimonNarration.buffer(SimonPhase.TWO));
        assertTrue(SimonNarration.buffer(SimonPhase.TWO) > SimonNarration.buffer(SimonPhase.THREE));
        assertTrue(SimonNarration.buffer(SimonPhase.THREE) > SimonNarration.buffer(SimonPhase.FOUR));
        assertTrue(SimonNarration.buffer(SimonPhase.FOUR) >= SimonNarration.buffer(SimonPhase.FINAL));
        assertTrue(plan(SimonPhase.ONE, true).timerStart() > plan(SimonPhase.FOUR, true).timerStart(),
                "Simon is slower on EASY than on NIGHTMARE");
    }

    @Test
    void withoutVoiceTheTextStillPacesTheCommand() {
        SimonNarration n = plan(SimonPhase.TWO, false);
        assertTrue(n.prefixTokens().isEmpty() && n.commandTokens().isEmpty());
        assertTrue(n.commandTicks() >= (int) Math.ceil("JUMP AND SNEAK".length() / (double) tuning.typeCharsPerTick()));
    }

    @Test
    void typedTextAndVoiceFinishTogether() {
        SimonNarration n = plan(SimonPhase.ONE, true);
        SimonTypewriter t = SimonTypewriter.timed("SIMON SAYS", "JUMP AND SNEAK", n);
        int tick = 0;
        SimonTypewriter.Frame frame;
        boolean commandSeenBeforeVoice = false;
        do {
            frame = t.next();
            tick++;
            if (!frame.subtitle().isEmpty() && tick <= n.commandStart()) {
                commandSeenBeforeVoice = true;
            }
            if (tick <= n.prefixTicks()) {
                assertTrue(frame.subtitle().isEmpty(), "no command text while SIMON SAYS is spoken");
            }
        } while (!frame.done());
        assertFalse(commandSeenBeforeVoice, "the command appears with its first spoken word");
        assertEquals(n.revealTick(), tick, "fully shown exactly when the last word is spoken");
        assertEquals("JUMP AND SNEAK", frame.subtitle());
        assertEquals(n.revealTick(), t.totalTicks());
    }

    @Test
    void fakeCommandsWithoutPrefixAreTimedToo() {
        SimonNarration n = SimonNarration.plan("", "JUMP", List.of("jump"), SimonPhase.THREE, tuning, true, clips);
        assertEquals(0, n.prefixTicks());
        assertEquals(0, n.commandStart());
        assertTrue(n.revealTick() >= 9);
    }

    @Test
    void everyGradeHasItsOwnLookAndVoice() {
        assertEquals("easy", SimonDifficulty.voiceToken(SimonPhase.ONE));
        assertEquals("normal", SimonDifficulty.voiceToken(SimonPhase.TWO));
        assertEquals("hard", SimonDifficulty.voiceToken(SimonPhase.THREE));
        assertEquals("nightmare", SimonDifficulty.voiceToken(SimonPhase.FOUR));
        assertEquals("final_round", SimonDifficulty.voiceToken(SimonPhase.FINAL));
        assertTrue(SimonDifficulty.decoysHaveTell(SimonPhase.ONE));
        assertFalse(SimonDifficulty.decoysHaveTell(SimonPhase.TWO), "from NORMAL on the prefix has to be read");
        assertFalse(SimonDifficulty.decoysHaveTell(SimonPhase.THREE), "no tells from HARD on");
        assertFalse(SimonDifficulty.decoysHaveTell(SimonPhase.FINAL));
        long distinct = Arrays.stream(SimonPhase.values()).map(SimonDifficulty::glow).distinct().count();
        assertEquals(5, distinct, "each grade lights the room differently");
    }
}
