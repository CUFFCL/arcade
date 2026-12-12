package com.cuffcl.arcade.fx;

/**
 * Per-player cosmetic intensity. Gameplay-critical effects are always delivered; only the
 * amount of decorative particles and optional visuals scale with the profile.
 */
public enum EffectsProfile {
    LOW(0.2, false),
    NORMAL(1.0, true),
    HIGH(1.6, true);

    private final double cosmeticMultiplier;
    private final boolean optionalVisuals;

    EffectsProfile(double cosmeticMultiplier, boolean optionalVisuals) {
        this.cosmeticMultiplier = cosmeticMultiplier;
        this.optionalVisuals = optionalVisuals;
    }

    public double cosmeticMultiplier() {
        return cosmeticMultiplier;
    }

    /** Whether purely decorative extras (trails, ambient sparkles) should be shown. */
    public boolean optionalVisuals() {
        return optionalVisuals;
    }

    /** Scales a cosmetic particle count, never returning less than {@code minimum}. */
    public int scale(int count, int minimum) {
        return Math.max(minimum, (int) Math.round(count * cosmeticMultiplier));
    }
}
