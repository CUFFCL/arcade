package com.cuffcl.arcade.game.games.simonsays.challenge;

import com.cuffcl.arcade.game.ColorZone;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Everything Simon can say, one pre-recorded clip per line. A command's display text and its voice
 * are made from the same steps: every step's text has a line of its own ({@link #stepToken}), every
 * prefix (the real one and the fakes) has one ({@link #prefixToken}), and the words between steps
 * ("THEN", "AND") are lines too, so what players hear is exactly what they read.
 *
 * <p>Token {@code t} is the sound id {@code voice.t}, played from the resource pack as
 * {@code arcade:simon_voice.t} ({@code resourcepack/assets/arcade/sounds/simon_voice/t.ogg}). The
 * clips are generated from {@link #lines()} (exported to {@code resourcepack/simon-voice-lines.json};
 * a test keeps the two equal) and the pack build fails if one is missing. To replace the voice,
 * replace the files: nothing here names a voice actor or a recording.
 */
public final class SimonVoiceLibrary {

    /** The one prefix that makes a command real. */
    public static final String REAL_PREFIX = "prefix_simon_says";
    public static final String THEN = "word_then";
    public static final String AND = "word_and";

    /**
     * Spoken form of each fake prefix. Look-alikes for the eye only (digits: S1MON, SIM0N, 5IMON,
     * SIMON 5AYS, SIMON SAY5; spelling: SIMONSAYS, SIMON SAYZ) would sound like the real prefix read
     * aloud, so Simon says the command without a prefix (hearing "Simon says" is always the real thing).
     */
    private static final Map<String, String> PREFIX_SPEECH = new LinkedHashMap<>();
    /** Announcements (moments of the game, not commands), with their spoken lines. */
    private static final Map<String, String> ANNOUNCEMENTS = new LinkedHashMap<>();
    private static final Map<String, String> LINES;

    static {
        PREFIX_SPEECH.put("SIMON SAYS", "Simon says");
        PREFIX_SPEECH.put("PLEASE", "Please");
        PREFIX_SPEECH.put("LIMON SAYS", "Limon says");
        PREFIX_SPEECH.put("XIMON SAYS", "Ximon says");
        PREFIX_SPEECH.put("DO THIS", "Do this");
        PREFIX_SPEECH.put("COMMAND:", "Command");
        PREFIX_SPEECH.put("SIMON SAY", "Simon say");
        PREFIX_SPEECH.put("SIMON SAID", "Simon said");
        PREFIX_SPEECH.put("SIMON WANTS YOU TO", "Simon wants you to");
        PREFIX_SPEECH.put("THE COMMAND IS", "The command is");
        PREFIX_SPEECH.put("SAYS SIMON", "Says Simon");
        PREFIX_SPEECH.put("SIMON TELLS YOU TO", "Simon tells you to");
        PREFIX_SPEECH.put("SIMON THINKS YOU SHOULD", "Simon thinks you should");
        PREFIX_SPEECH.put("CAPTAIN SIMON SAYS", "Captain Simon says");
        PREFIX_SPEECH.put("MR SIMON SAYS", "Mister Simon says");
        PREFIX_SPEECH.put("SALMON SAYS", "Salmon says");
        PREFIX_SPEECH.put("LISTEN UP", "Listen up");
        PREFIX_SPEECH.put("QUICK", "Quick");
        PREFIX_SPEECH.put("SIMON ASKS YOU TO", "Simon asks you to");
        PREFIX_SPEECH.put("SIMON WOULD SAY", "Simon would say");
        PREFIX_SPEECH.put("SIMONE SAYS", "Simone says");
        PREFIX_SPEECH.put("SIMEON SAYS", "Simeon says");
        PREFIX_SPEECH.put("SIMON ORDERS", "Simon orders");
        PREFIX_SPEECH.put("SIMON STAYS", "Simon stays");
        PREFIX_SPEECH.put("SIMON PLAYS", "Simon plays");

        ANNOUNCEMENTS.put("let_the_games_begin", "Let the games begin.");
        ANNOUNCEMENTS.put("intro", "I am Simon. Do what I say. But only when Simon says.");
        ANNOUNCEMENTS.put("get_ready", "Get ready.");
        ANNOUNCEMENTS.put("easy", "Easy.");
        ANNOUNCEMENTS.put("normal", "Normal.");
        ANNOUNCEMENTS.put("hard", "Hard.");
        ANNOUNCEMENTS.put("nightmare", "Nightmare.");
        ANNOUNCEMENTS.put("difficulty_increased", "Difficulty increased.");
        ANNOUNCEMENTS.put("final_round", "Final round.");
        ANNOUNCEMENTS.put("good", "Good.");
        ANNOUNCEMENTS.put("correct", "Correct.");
        ANNOUNCEMENTS.put("wrong", "Wrong.");
        ANNOUNCEMENTS.put("too_slow", "Too slow.");
        ANNOUNCEMENTS.put("eliminated", "Eliminated.");
        ANNOUNCEMENTS.put("you_win", "You win.");

        Map<String, String> lines = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : PREFIX_SPEECH.entrySet()) {
            lines.put(slugToken("prefix_", e.getKey()), e.getValue());
        }
        for (String text : commandTexts()) {
            lines.put(phraseToken(text), sentence(text));
        }
        lines.put(THEN, "then");
        lines.put(AND, "and");
        lines.putAll(ANNOUNCEMENTS);
        LINES = Collections.unmodifiableMap(lines);
    }

    private SimonVoiceLibrary() {
    }

    /** Every line: token to the words spoken. */
    public static Map<String, String> lines() {
        return LINES;
    }

    public static boolean has(String token) {
        return LINES.containsKey(token);
    }

    /** The prefix's line, or null when it is not spoken (no prefix, or a look-alike made with digits). */
    public static String prefixToken(String prefix) {
        if (prefix == null || prefix.isEmpty() || !PREFIX_SPEECH.containsKey(prefix)) {
            return null;
        }
        return slugToken("prefix_", prefix);
    }

    /** Whether this prefix has a line of its own (see {@link #prefixToken}). */
    public static boolean spoken(String prefix) {
        return prefixToken(prefix) != null;
    }

    public static String stepToken(Step step) {
        return phraseToken(step.text());
    }

    /** The line for a command text as shown ("STAND ON RED" is {@code cmd_stand_on_red}). */
    public static String phraseToken(String text) {
        return slugToken("cmd_", text);
    }

    /** What the tokens say, in order, as one line of text. */
    public static String spokenText(List<String> tokens) {
        List<String> words = new ArrayList<>();
        for (String token : tokens) {
            String line = LINES.get(token);
            words.add(line == null ? "[" + token + "]" : line);
        }
        return String.join(" ", words);
    }

    /** Lower case letters, digits and single spaces only: for comparing what is shown with what is said. */
    public static String normalize(String text) {
        String t = text.toLowerCase(Locale.ROOT).replace("mr ", "mister ");
        t = t.replaceAll("[^a-z0-9 ]", " ").replaceAll(" +", " ").trim();
        return t;
    }

    /** Every command text the generator can show: each step with every parameter, and the fixed sentences. */
    static List<String> commandTexts() {
        List<String> out = new ArrayList<>();
        for (SimonAction action : SimonAction.values()) {
            if (action.needsColor()) {
                for (ColorZone color : ColorZone.values()) {
                    out.add(Step.color(action, color).text());
                }
            } else if (action.needsSlot()) {
                for (int slot = 1; slot <= 9; slot++) {
                    out.add(Step.slot(slot).text());
                }
            } else if (action.kind() == SimonAction.Kind.EVENT) {
                for (int count = 1; count <= 3; count++) {
                    out.add(Step.times(action, count).text());
                }
            } else {
                out.add(Step.of(action).text());
            }
        }
        out.addAll(SimonChallengeGenerator.FIXED_TEXTS);
        for (ColorZone color : ColorZone.values()) {
            out.add(SimonChallengeGenerator.rememberColorText(color));
        }
        for (int slot = 1; slot <= 9; slot++) {
            out.add(SimonChallengeGenerator.rememberSlotText(slot));
        }
        return out;
    }

    /** "STAND ON RED" -> "Stand on red." */
    static String sentence(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1) + ".";
    }

    private static String slugToken(String kind, String text) {
        return kind + text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
    }
}
