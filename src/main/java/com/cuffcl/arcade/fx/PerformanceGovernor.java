package com.cuffcl.arcade.fx;

import java.util.Locale;
import java.util.function.DoubleSupplier;

/**
 * Server-wide visual quality: LOW, BALANCED or HIGH scales decorative particles and turns optional
 * sounds off on LOW. Gameplay never changes: collision, timing, warnings and critical effects are the
 * same on every level.
 *
 * <p>With {@code adaptive} on, it watches the server's average tick time once a second. When the tick
 * time stays above {@code msptHigh} for {@code sustainSeconds} it steps one level down; when it stays
 * below {@code msptRecover} for twice as long it steps back up, never above the configured level.
 * After any change it holds for {@code holdSeconds}, so it cannot flicker between levels.
 */
public final class PerformanceGovernor {

    /** Visual levels. */
    public enum Level {
        LOW(0.35, false), BALANCED(0.7, true), HIGH(1.0, true);

        private final double cosmeticScale;
        private final boolean cosmeticSounds;

        Level(double cosmeticScale, boolean cosmeticSounds) {
            this.cosmeticScale = cosmeticScale;
            this.cosmeticSounds = cosmeticSounds;
        }

        public double cosmeticScale() {
            return cosmeticScale;
        }

        public boolean cosmeticSounds() {
            return cosmeticSounds;
        }

        public static Level parse(String raw, Level fallback) {
            try {
                return valueOf(raw.trim().toUpperCase(Locale.ROOT));
            } catch (RuntimeException ex) {
                return fallback;
            }
        }
    }

    /** Settings. */
    public record Settings(Level profile, boolean adaptive, double msptHigh, double msptRecover, int sustainSeconds,
                           int holdSeconds) {

        public static Settings defaults() {
            return new Settings(Level.BALANCED, true, 40, 25, 10, 60);
        }
    }

    private static volatile PerformanceGovernor current = new PerformanceGovernor(Settings.defaults(), () -> 0);

    private volatile Settings settings;
    private final DoubleSupplier mspt;
    private volatile Level level;
    private int highFor;
    private int lowFor;
    private int holdLeft;
    private int changes;

    public PerformanceGovernor(Settings settings, DoubleSupplier mspt) {
        this.settings = settings;
        this.mspt = mspt;
        this.level = settings.profile();
    }

    /** The governor every session uses. */
    public static PerformanceGovernor current() {
        return current;
    }

    public static void install(PerformanceGovernor governor) {
        current = governor;
    }

    public void configure(Settings next) {
        this.settings = next;
        this.level = next.profile();
        highFor = 0;
        lowFor = 0;
        holdLeft = 0;
    }

    public Settings settings() {
        return settings;
    }

    public Level level() {
        return level;
    }

    /** How many times the level changed since start (diagnostics). */
    public int changes() {
        return changes;
    }

    /** Scales a decorative particle count; never below 1 for a count that was above 0. */
    public int cosmetic(int count) {
        if (count <= 0) {
            return 0;
        }
        return Math.max(1, (int) Math.round(count * level.cosmeticScale()));
    }

    public double cosmeticScale() {
        return level.cosmeticScale();
    }

    public boolean cosmeticSounds() {
        return level.cosmeticSounds();
    }

    /** One sample, once a second. Returns the level after it. */
    public Level sample() {
        Settings s = settings;
        if (!s.adaptive()) {
            return level;
        }
        double ms;
        try {
            ms = mspt.getAsDouble();
        } catch (RuntimeException unsupported) {
            return level;
        }
        if (holdLeft > 0) {
            holdLeft--;
        }
        if (ms > s.msptHigh()) {
            highFor++;
            lowFor = 0;
        } else if (ms < s.msptRecover()) {
            lowFor++;
            highFor = 0;
        } else {
            highFor = 0;
            lowFor = 0;
        }
        if (holdLeft == 0 && highFor >= s.sustainSeconds() && level.ordinal() > 0) {
            level = Level.values()[level.ordinal() - 1];
            changed();
        } else if (holdLeft == 0 && lowFor >= s.sustainSeconds() * 2 && level.ordinal() < s.profile().ordinal()) {
            level = Level.values()[level.ordinal() + 1];
            changed();
        }
        return level;
    }

    private void changed() {
        changes++;
        highFor = 0;
        lowFor = 0;
        holdLeft = settings.holdSeconds();
    }
}
