package com.cuffcl.arcade.game.games.simonsays.challenge;

import com.cuffcl.arcade.game.ColorZone;
import java.util.List;

/**
 * One generated command.
 *
 * @param real            true only when the command starts with the exact "SIMON SAYS" prefix
 * @param prefix          shown prefix ("SIMON SAYS", a decoy like "SIMON SAID", or empty)
 * @param command         command text after the prefix
 * @param voiceTokens     reusable voice clips to play, in order
 * @param requirement     the rule evaluated for this command
 * @param responseTicks   time players get after the text is shown
 * @param difficulty      1-5
 * @param signature       compact identity used to avoid repeats
 * @param rememberColor   colour Simon asks to remember (memory set), or null
 * @param rememberSlot    slot Simon asks to remember, or 0
 * @param recallColor     colour the player is expected to recall, or null
 * @param recallSlot      slot the player is expected to recall, or 0
 */
public record SimonChallenge(boolean real, String prefix, String command, List<String> voiceTokens,
                             Requirement requirement, int responseTicks, int difficulty, String signature,
                             ColorZone rememberColor, int rememberSlot, ColorZone recallColor, int recallSlot) {

    public static final String SIMON_PREFIX = "SIMON SAYS";

    public SimonChallenge {
        voiceTokens = List.copyOf(voiceTokens);
    }

    /**
     * The one rule players learn: a command is real only when its text starts with exactly
     * {@code SIMON SAYS} followed by a space and the command. "SIMON SAYSJUMP", "SIMON SAY JUMP",
     * "S1MON SAYS JUMP", "CAPTAIN SIMON SAYS JUMP" and "SIMON SAYS" alone are not.
     */
    public static boolean isReal(String fullText) {
        if (fullText == null || !fullText.startsWith(SIMON_PREFIX + " ")) {
            return false;
        }
        return !fullText.substring(SIMON_PREFIX.length() + 1).isBlank();
    }

    /** Full text as shown, e.g. "SIMON SAYS JUMP THEN SNEAK". */
    public String fullText() {
        return prefix.isEmpty() ? command : prefix + " " + command;
    }

    /** Whether the exact Simon prefix is present (the only thing that makes a command real). */
    public boolean hasSimonPrefix() {
        return SIMON_PREFIX.equals(prefix);
    }

    /** Whether this decoy can be failed at all (stillness decoys cannot). */
    public boolean decoyCanFail() {
        return switch (requirement) {
            case Requirement.Single s -> s.step().action().fakeable();
            case Requirement.All a -> a.steps().stream().anyMatch(st -> st.action().fakeable());
            case Requirement.Sequence q -> q.steps().stream().anyMatch(st -> st.action().fakeable());
            case Requirement.SneakUntilBell b -> true;
            case Requirement.MoveWhileTone m -> true;
            case Requirement.MoveThenFreeze f -> true;
            case Requirement.StillUntilCue c -> false;
            case Requirement.Remember r -> false;
        };
    }
}
