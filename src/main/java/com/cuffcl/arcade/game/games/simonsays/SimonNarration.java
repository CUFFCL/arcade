package com.cuffcl.arcade.game.games.simonsays;

import com.cuffcl.arcade.game.games.simonsays.challenge.SimonPhase;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * One command's narration timeline, so text, voice and the response timer stay in step:
 *
 * <pre>
 * 0                prefix types while Simon says "SIMON SAYS"
 * prefixTicks      a short beat ("SIMON SAYS...")
 * commandStart     the command types while Simon speaks its words
 * revealTick       the whole command is readable and spoken: input counts from here
 * timerStart       after a reaction buffer the response timer starts
 * deadline         timerStart + response ticks
 * </pre>
 *
 * Typing never outruns the voice and the voice never trails behind the open window. The reaction
 * buffer is generous on EASY and short (never zero) on NIGHTMARE and in the final round. Pure.
 */
public record SimonNarration(int prefixTicks, int beatTicks, int commandTicks, int bufferTicks,
                             List<String> prefixTokens, List<String> commandTokens) {

    /** Gap between two voice clips of one command. */
    public static final int CLIP_GAP = 1;

    public int commandStart() {
        return prefixTicks + beatTicks;
    }

    public int revealTick() {
        return commandStart() + commandTicks;
    }

    public int timerStart() {
        return revealTick() + bufferTicks;
    }

    /** Ticks after the reveal before the response timer starts, per difficulty. */
    public static int buffer(SimonPhase phase) {
        return switch (phase) {
            case ONE -> 10;
            case TWO -> 7;
            case THREE -> 5;
            case FOUR -> 3;
            case FINAL -> 2;
        };
    }

    /** The beat after "SIMON SAYS", per difficulty. */
    public static int beat(SimonPhase phase, int configured) {
        return switch (phase) {
            case ONE -> configured + 2;
            case TWO -> configured;
            case THREE -> Math.max(2, configured - 1);
            case FOUR, FINAL -> Math.max(1, configured / 2);
        };
    }

    /** Spoken length of a run of clips, including the gaps between them. */
    public static int spoken(List<String> tokens, ToIntFunction<String> clipTicks) {
        int total = 0;
        for (int i = 0; i < tokens.size(); i++) {
            total += Math.max(4, clipTicks.applyAsInt("voice." + tokens.get(i)));
            if (i + 1 < tokens.size()) {
                total += CLIP_GAP;
            }
        }
        return total;
    }

    /**
     * Plans a command. Typing takes at least {@code chars / charsPerTick} ticks and at least as long
     * as the matching voice clips, so the last word appears as it is spoken.
     *
     * @param voiceTokens all voice tokens of the command; a leading prefix line ({@code prefix_...}) is the prefix
     * @param clipTicks   duration of a voice cue id ({@code voice.<token>}), 0 when voice is off
     */
    public static SimonNarration plan(String prefix, String command, List<String> voiceTokens, SimonPhase phase,
                                      SimonTuning tuning, boolean voice, ToIntFunction<String> clipTicks) {
        boolean prefixed = prefix != null && !prefix.isEmpty();
        boolean voicePrefix = voice && !voiceTokens.isEmpty() && voiceTokens.get(0).startsWith("prefix_");
        List<String> prefixTokens = voicePrefix ? voiceTokens.subList(0, 1) : List.of();
        List<String> commandTokens = !voice ? List.of() : voicePrefix ? voiceTokens.subList(1, voiceTokens.size())
                : voiceTokens;
        int prefixTyping = prefixed ? ceilDiv(prefix.length(), Math.max(1, tuning.prefixCharsPerTick())) : 0;
        int prefixTicks = prefixed ? Math.max(prefixTyping, spoken(prefixTokens, clipTicks)) : 0;
        int beat = prefixed ? beat(phase, tuning.typeBeatTicks()) : 0;
        int commandTyping = ceilDiv(command.length(), Math.max(1, tuning.typeCharsPerTick()));
        int commandTicks = Math.max(Math.max(1, commandTyping), spoken(commandTokens, clipTicks));
        return new SimonNarration(prefixTicks, beat, commandTicks, buffer(phase), List.copyOf(prefixTokens),
                List.copyOf(commandTokens));
    }

    private static int ceilDiv(int a, int b) {
        return (a + b - 1) / b;
    }
}
