package com.cuffcl.arcade.game.games.simonsays;

/**
 * Simon has one voice: a channel that books speech so clips never talk over each other.
 *
 * <ul>
 *   <li>COMMAND speech (the words of the command being typed) always starts on time - the text is
 *       paced to it - and books the channel for its length.</li>
 *   <li>ANNOUNCE speech (LET THE GAMES BEGIN, DIFFICULTY INCREASED, the grade, FINAL ROUND, YOU
 *       WIN) waits until Simon is free.</li>
 *   <li>FEEDBACK (GOOD, WRONG) is optional: it plays only if Simon is free within a few ticks,
 *       otherwise it is dropped (the strike title and sound still show it).</li>
 * </ul>
 * Pure; times are in ticks of any monotonic clock.
 */
public final class SimonVoice {

    public enum Kind { COMMAND, ANNOUNCE, FEEDBACK }

    /** Longest a feedback line may wait for the channel. */
    public static final int FEEDBACK_PATIENCE = 6;
    /** Silence kept between two separate utterances. */
    public static final int BREATH = 2;

    private long busyUntil = Long.MIN_VALUE;

    /**
     * Books {@code length} ticks of speech at {@code now}. Returns the delay in ticks after which it
     * should start, or -1 when it should not be spoken.
     */
    public long book(long now, int length, Kind kind) {
        if (length <= 0) {
            return 0;
        }
        long free = busyUntil == Long.MIN_VALUE ? now : busyUntil + BREATH;
        long start = switch (kind) {
            case COMMAND -> now;
            case ANNOUNCE -> Math.max(now, free);
            case FEEDBACK -> free - now > FEEDBACK_PATIENCE ? -1 : Math.max(now, free);
        };
        if (start < 0) {
            return -1;
        }
        busyUntil = Math.max(busyUntil, start + length);
        return start - now;
    }

    /** Tick at which Simon finishes everything booked so far. */
    public long busyUntil() {
        return busyUntil;
    }
}
