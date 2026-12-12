package com.cuffcl.arcade.scheduler;

import com.cuffcl.arcade.util.WeightedPicker;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.random.RandomGenerator;

/**
 * Weighted game selection with history. The most recent game is never picked twice in a row when
 * an alternative exists, and other recent games are down-weighted by {@code repeatPenalty}
 * (stronger the more recent they are).
 */
public final class GameSelector {

    private GameSelector() {
    }

    /**
     * @param weights        candidate game ids with their configured weights (non-positive = disabled)
     * @param history        recently played games, most recent first
     * @param repeatPenalty  multiplier in [0, 1] applied to games in the history
     */
    public static Optional<String> select(Map<String, Double> weights, List<String> history, double repeatPenalty,
                                          RandomGenerator random) {
        long eligible = weights.values().stream().filter(w -> w > 0).count();
        WeightedPicker<String> picker = new WeightedPicker<>();
        String last = history.isEmpty() ? null : history.get(0);
        for (Map.Entry<String, Double> e : weights.entrySet()) {
            double weight = e.getValue();
            if (weight <= 0) {
                continue;
            }
            if (eligible > 1 && e.getKey().equals(last)) {
                continue;
            }
            int index = history.indexOf(e.getKey());
            if (index >= 0) {
                // Recent games get the full penalty, older entries in the history recover gradually.
                double recovery = (index + 1.0) / (history.size() + 1.0);
                weight *= repeatPenalty + (1 - repeatPenalty) * recovery;
            }
            picker.add(e.getKey(), weight);
        }
        return picker.pick(random);
    }
}
