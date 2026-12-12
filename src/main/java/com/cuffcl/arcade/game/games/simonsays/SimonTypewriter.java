package com.cuffcl.arcade.game.games.simonsays;

/**
 * Typing animation for one Simon command: the prefix ("SIMON SAYS") appears letter by letter in the
 * title, holds for a short dramatic beat with "...", then the command is typed quickly in the
 * subtitle. Commands without a prefix skip straight to the command. Pure, so the timing is tested.
 */
public final class SimonTypewriter {

    /** What the title and subtitle show on one tick. */
    public record Frame(String title, String subtitle, boolean prefixAdvanced, boolean done) {
    }

    private final String prefix;
    private final String command;
    private final int prefixCharsPerTick;
    private final int commandCharsPerTick;
    private final int beatTicks;
    private int prefixShown;
    private int beatLeft;
    private int commandShown;
    /** Timed mode (synced to the voice): ticks for the prefix and the command, or -1. */
    private int prefixTicks = -1;
    private int commandTicks = -1;
    private int tick;

    public SimonTypewriter(String prefix, String command, int prefixCharsPerTick, int commandCharsPerTick, int beatTicks) {
        this.prefix = prefix == null ? "" : prefix;
        this.command = command;
        this.prefixCharsPerTick = Math.max(1, prefixCharsPerTick);
        this.commandCharsPerTick = Math.max(1, commandCharsPerTick);
        this.beatTicks = Math.max(0, beatTicks);
        this.beatLeft = this.beatTicks;
    }

    /** Typing speeds for a difficulty level: later phases type faster and pause less. */
    public static SimonTypewriter forLevel(String prefix, String command, int level, SimonTuning tuning) {
        boolean late = level >= 4;
        int prefixSpeed = late ? Math.max(2, tuning.prefixCharsPerTick()) : tuning.prefixCharsPerTick();
        int beat = late ? tuning.typeBeatTicks() / 2 : tuning.typeBeatTicks();
        return new SimonTypewriter(prefix, command, prefixSpeed, tuning.typeCharsPerTick(), beat);
    }

    /**
     * A typewriter paced by a narration plan: the prefix is revealed evenly over its voice clip,
     * then the beat, then the command evenly over its spoken words, so text and voice end together.
     */
    public static SimonTypewriter timed(String prefix, String command, SimonNarration plan) {
        SimonTypewriter t = new SimonTypewriter(prefix, command, 1, 1, plan.beatTicks());
        t.prefixTicks = plan.prefixTicks();
        t.commandTicks = Math.max(1, plan.commandTicks());
        return t;
    }

    private Frame timedNext() {
        tick++;
        if (!prefix.isEmpty() && tick <= prefixTicks) {
            int before = prefixShown;
            prefixShown = Math.min(prefix.length(), wordEnd(prefix, (int) Math.ceil(prefix.length() * tick
                    / (double) Math.max(1, prefixTicks))));
            String shown = prefix.substring(0, prefixShown) + (prefixShown == prefix.length() ? "..." : "");
            return new Frame(shown, "", prefixShown > before, false);
        }
        int intoCommand = tick - (prefix.isEmpty() ? 0 : prefixTicks + beatTicks);
        if (!prefix.isEmpty() && intoCommand <= 0) {
            return new Frame(prefix + "...", "", false, false);
        }
        commandShown = Math.min(command.length(), wordEnd(command, (int) Math.ceil(command.length() * intoCommand
                / (double) commandTicks)));
        boolean done = intoCommand >= commandTicks;
        if (done) {
            commandShown = command.length();
        }
        return new Frame(prefix.isEmpty() ? "" : prefix + "...", command.substring(0, commandShown), false, done);
    }

    /** Never ends a reveal on a space. */
    private static int wordEnd(String text, int shown) {
        int out = Math.max(0, Math.min(text.length(), shown));
        while (out < text.length() && out > 0 && text.charAt(out - 1) == ' ') {
            out++;
        }
        return out;
    }

    /** Advances one tick and returns what to show. */
    public Frame next() {
        if (prefixTicks >= 0) {
            return timedNext();
        }
        if (prefixShown < prefix.length()) {
            prefixShown = advance(prefix, prefixShown, prefixCharsPerTick);
            String shown = prefix.substring(0, prefixShown) + (prefixShown == prefix.length() ? "..." : "");
            return new Frame(shown, "", true, false);
        }
        if (!prefix.isEmpty() && beatLeft > 0) {
            beatLeft--;
            return new Frame(prefix + "...", "", false, false);
        }
        commandShown = advance(command, commandShown, commandCharsPerTick);
        return new Frame(prefix.isEmpty() ? "" : prefix + "...", command.substring(0, commandShown), false,
                commandShown >= command.length());
    }

    /** Total ticks the animation takes. */
    public int totalTicks() {
        if (prefixTicks >= 0) {
            return (prefix.isEmpty() ? 0 : prefixTicks + beatTicks) + commandTicks;
        }
        SimonTypewriter copy = new SimonTypewriter(prefix, command, prefixCharsPerTick, commandCharsPerTick, beatTicks);
        int ticks = 0;
        while (!copy.next().done()) {
            ticks++;
        }
        return ticks + 1;
    }

    /** Reveals {@code speed} visible characters; a space is revealed together with the letter after it. */
    private static int advance(String text, int shown, int speed) {
        int out = shown;
        for (int i = 0; i < speed && out < text.length(); i++) {
            out++;
            while (out < text.length() && text.charAt(out - 1) == ' ') {
                out++;
            }
        }
        return out;
    }
}
