package com.cuffcl.arcade.game.games.pulsetiles;

import com.cuffcl.arcade.config.ConfigReader;
import java.util.ArrayList;
import java.util.List;

/** Pulse Tiles tunables from {@code games.yml -> games.pulse_tiles.tuning}. */
public record PulseTuning(List<Double> revealSeconds, int roundsPerStep, double finalRevealSeconds, int dropTicks,
                          int pauseTicks, boolean shuffle, int shuffleTicks, int finalColors, int blackoutWarningTicks,
                          boolean push, int pushCooldownSeconds, double pushStrength, double pushLift, double pushRange) {

    public static PulseTuning defaults() {
        return new PulseTuning(List.of(5.0, 4.0, 3.0, 2.0, 1.5), 2, 1.25, 40, 16, true, 14, 2, 60,
                true, 30, 0.95, 0.38, 3.5);
    }

    public static PulseTuning load(ConfigReader r) {
        PulseTuning d = defaults();
        List<Double> steps = new ArrayList<>();
        for (String raw : r.getStringList("reveal-seconds", List.of("5", "4", "3", "2", "1.5"))) {
            try {
                double v = Double.parseDouble(raw.trim());
                if (v >= 0.75 && v <= 15) {
                    steps.add(v);
                } else {
                    r.warn("reveal-seconds", "value " + v + " ignored (allowed 0.75..15)");
                }
            } catch (NumberFormatException ex) {
                r.warn("reveal-seconds", "'" + raw + "' is not a number");
            }
        }
        if (steps.isEmpty()) {
            steps = d.revealSeconds();
        }
        return new PulseTuning(List.copyOf(steps),
                r.getInt("rounds-per-step", d.roundsPerStep(), 1, 10),
                r.getDouble("final-reveal-seconds", d.finalRevealSeconds(), 0.75, 10),
                r.getInt("drop-ticks", d.dropTicks(), 10, 200),
                r.getInt("pause-ticks", d.pauseTicks(), 0, 100),
                r.getBoolean("shuffle", d.shuffle()),
                r.getInt("shuffle-ticks", d.shuffleTicks(), 4, 40),
                r.getInt("final-colors", d.finalColors(), 2, 8),
                r.getInt("blackout-warning-ticks", d.blackoutWarningTicks(), 20, 200),
                r.getBoolean("push", d.push()),
                r.getInt("push-cooldown-seconds", d.pushCooldownSeconds(), 5, 120),
                r.getDouble("push-strength", d.pushStrength(), 0.2, 2.0),
                r.getDouble("push-lift", d.pushLift(), 0.0, 0.8),
                r.getDouble("push-range", d.pushRange(), 2.0, 6.0));
    }
}
