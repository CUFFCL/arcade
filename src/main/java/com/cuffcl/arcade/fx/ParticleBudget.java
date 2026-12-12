package com.cuffcl.arcade.fx;

/**
 * Per-tick particle budget for one session. Critical particles always pass but still count, so
 * cosmetic effects automatically yield when gameplay effects are busy.
 */
public final class ParticleBudget {

    private final int perTick;
    private long currentTick = Long.MIN_VALUE;
    private int used;
    private long totalSpent;
    private long totalDenied;
    private int peak;

    public ParticleBudget(int perTick) {
        this.perTick = Math.max(1, perTick);
    }

    private void roll(long tick) {
        if (tick != currentTick) {
            peak = Math.max(peak, used);
            currentTick = tick;
            used = 0;
        }
    }

    /**
     * Requests particles for a cosmetic effect. Returns the number actually granted, which may
     * be lower than requested (possibly zero) when the budget for this tick is exhausted.
     */
    public int requestCosmetic(long tick, int amount) {
        roll(tick);
        int granted = Math.max(0, Math.min(amount, perTick - used));
        used += granted;
        totalSpent += granted;
        totalDenied += amount - granted;
        return granted;
    }

    /** Records particles for a gameplay-critical effect. Always granted. */
    public int requestCritical(long tick, int amount) {
        roll(tick);
        used += amount;
        totalSpent += amount;
        return amount;
    }

    public int perTick() {
        return perTick;
    }

    public int usedThisTick() {
        return used;
    }

    public int peak() {
        return Math.max(peak, used);
    }

    public long totalSpent() {
        return totalSpent;
    }

    public long totalDenied() {
        return totalDenied;
    }
}
