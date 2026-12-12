package com.cuffcl.arcade.debug;

/** Rolling tick-time statistics with constant memory and no allocation per sample. */
public final class TickTimer {

    private final long[] samples;
    private int index;
    private int count;
    private long max;
    private long start;

    public TickTimer(int window) {
        this.samples = new long[Math.max(1, window)];
    }

    public void begin() {
        start = System.nanoTime();
    }

    public void end() {
        record(System.nanoTime() - start);
    }

    public void record(long nanos) {
        samples[index] = nanos;
        index = (index + 1) % samples.length;
        count = Math.min(count + 1, samples.length);
        max = Math.max(max, nanos);
    }

    public double averageMillis() {
        if (count == 0) {
            return 0;
        }
        long sum = 0;
        for (int i = 0; i < count; i++) {
            sum += samples[i];
        }
        return sum / (double) count / 1_000_000.0;
    }

    public double maxMillis() {
        return max / 1_000_000.0;
    }
}
