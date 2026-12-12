package com.cuffcl.arcade.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.random.RandomGenerator;

/** Weighted random selection over a small list of entries. Entries with weight <= 0 are ignored. */
public final class WeightedPicker<T> {

    private final List<T> items = new ArrayList<>();
    private final List<Double> weights = new ArrayList<>();
    private double total;

    public WeightedPicker<T> add(T item, double weight) {
        if (weight > 0 && Double.isFinite(weight)) {
            items.add(item);
            weights.add(weight);
            total += weight;
        }
        return this;
    }

    public boolean isEmpty() {
        return items.isEmpty();
    }

    public int size() {
        return items.size();
    }

    public Optional<T> pick(RandomGenerator random) {
        if (items.isEmpty()) {
            return Optional.empty();
        }
        double roll = random.nextDouble() * total;
        double cumulative = 0;
        for (int i = 0; i < items.size(); i++) {
            cumulative += weights.get(i);
            if (roll < cumulative) {
                return Optional.of(items.get(i));
            }
        }
        return Optional.of(items.get(items.size() - 1));
    }
}
