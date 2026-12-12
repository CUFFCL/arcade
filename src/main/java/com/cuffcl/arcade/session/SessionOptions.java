package com.cuffcl.arcade.session;

import com.cuffcl.arcade.game.QaRequest;

/**
 * Creation options of a session.
 *
 * @param testMode       staff arena test: no invitation broadcast, minimum one player, no rewards
 *                       or stats
 * @param queueSeconds   queue duration override, or -1 for the configured value
 * @param initiator      who started the event (scheduler, staff name, API plugin)
 * @param qa             visual QA preview, or null for a normal session
 * @param seed           fixed random seed (0 = random), so QA previews can be replayed identically
 */
public record SessionOptions(boolean testMode, int queueSeconds, String initiator, QaRequest qa, long seed) {

    public SessionOptions(boolean testMode, int queueSeconds, String initiator) {
        this(testMode, queueSeconds, initiator, null, 0L);
    }

    /** A visual QA preview: always a test session (no rewards, stats or wins) with a one second queue. */
    public static SessionOptions qa(String by, QaRequest request, long seed) {
        if (request == null) {
            throw new IllegalArgumentException("QA request required");
        }
        return new SessionOptions(true, 1, by, request, seed);
    }

    public static SessionOptions scheduled() {
        return new SessionOptions(false, -1, "scheduler");
    }

    public static SessionOptions forced(String by) {
        return new SessionOptions(false, -1, by);
    }

    public static SessionOptions test(String by) {
        return new SessionOptions(true, 3, by);
    }
}
