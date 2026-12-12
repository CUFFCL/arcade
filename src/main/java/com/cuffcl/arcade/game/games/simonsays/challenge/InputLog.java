package com.cuffcl.arcade.game.games.simonsays.challenge;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Per-player record of inputs (timestamped events) and periodic body samples during one Simon
 * command. Ticks are server ticks; evaluation never trusts client timing.
 */
public final class InputLog {

    /** Discrete inputs. */
    public enum Input { JUMP, SNEAK_PRESS, PUNCH, RIGHT_CLICK, SLOT_CHANGE, SPRINT_START }

    /** Body state at one tick. {@code slot} is the 0-based held hotbar slot. */
    public record Sample(long tick, double x, double y, double z, float yaw, float pitch, boolean sneaking,
                         boolean sprinting, int slot) { }

    private final Map<Input, List<Long>> events = new EnumMap<>(Input.class);
    private final List<Sample> samples = new ArrayList<>();

    public InputLog() {
        for (Input input : Input.values()) {
            events.put(input, new ArrayList<>());
        }
    }

    public void clear() {
        events.values().forEach(List::clear);
        samples.clear();
    }

    public void record(Input input, long tick) {
        events.get(input).add(tick);
    }

    public void sample(Sample sample) {
        samples.add(sample);
    }

    public List<Sample> samples() {
        return samples;
    }

    /** Number of events in [from, to]. */
    public int count(Input input, long from, long to) {
        int n = 0;
        for (long t : events.get(input)) {
            if (t >= from && t <= to) {
                n++;
            }
        }
        return n;
    }

    /** Tick of the {@code nth} (1-based) event at or after {@code from} and at most {@code to}, or -1. */
    public long nth(Input input, long from, long to, int nth) {
        int seen = 0;
        for (long t : events.get(input)) {
            if (t >= from && t <= to && ++seen == nth) {
                return t;
            }
        }
        return -1;
    }

    /** Latest sample at or before the tick, or the first sample if none is earlier. */
    public Sample at(long tick) {
        Sample best = null;
        for (Sample s : samples) {
            if (s.tick() <= tick) {
                best = s;
            } else {
                break;
            }
        }
        return best != null ? best : samples.isEmpty() ? null : samples.get(0);
    }

    /** Samples with from <= tick <= to. */
    public List<Sample> between(long from, long to) {
        List<Sample> out = new ArrayList<>();
        for (Sample s : samples) {
            if (s.tick() >= from && s.tick() <= to) {
                out.add(s);
            }
        }
        return out;
    }
}
