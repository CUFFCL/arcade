package com.cuffcl.arcade.util;

/** Tick related constants and formatting helpers. */
public final class Ticks {

    public static final int PER_SECOND = 20;
    public static final int MILLIS_PER_TICK = 50;

    private Ticks() {
    }

    /** Formats a tick count as {@code m:ss}. */
    public static String formatClock(long ticks) {
        long totalSeconds = Math.max(0, (ticks + PER_SECOND - 1) / PER_SECOND);
        long minutes = totalSeconds / 60;
        long seconds = totalSeconds % 60;
        return minutes + ":" + (seconds < 10 ? "0" : "") + seconds;
    }

    /** Formats a duration as {@code 4m 12s} or {@code 37s}. */
    public static String formatDuration(long ticks) {
        long totalSeconds = Math.max(0, ticks / PER_SECOND);
        long minutes = totalSeconds / 60;
        long seconds = totalSeconds % 60;
        return minutes > 0 ? minutes + "m " + seconds + "s" : seconds + "s";
    }

    /** Formats ticks as seconds with one decimal, e.g. {@code 12.4}. */
    public static String formatTenths(long ticks) {
        long tenths = Math.max(0, Math.round(ticks / 2.0));
        return (tenths / 10) + "." + (tenths % 10);
    }

    /** Converts a ping in milliseconds to a capped number of compensation ticks. */
    public static int pingCompensation(int pingMillis, int maxTicks) {
        if (pingMillis <= 0) {
            return 0;
        }
        return Math.min(maxTicks, (pingMillis + MILLIS_PER_TICK - 1) / MILLIS_PER_TICK);
    }
}
