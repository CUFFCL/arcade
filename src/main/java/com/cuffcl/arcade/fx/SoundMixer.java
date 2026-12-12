package com.cuffcl.arcade.fx;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Keeps each player's mix clear when many things happen at once. Per player and tick:
 *
 * <ul>
 *   <li>the same cue plays at most once (twice for CRITICAL ones): twenty meteors landing on one
 *       tick are one impact, not twenty stacked explosions;</li>
 *   <li>at most {@value #GAMEPLAY_PER_TICK} GAMEPLAY, {@value #AMBIENT_PER_TICK} AMBIENT and
 *       {@value #COSMETIC_PER_TICK} COSMETIC cues;</li>
 *   <li>a CRITICAL cue (Simon's voice, a hazard, victory) ducks the mix: AMBIENT and COSMETIC
 *       cues are held back for its length (at most two seconds) and ambience that is playing is
 *       stopped, so the critical information stays clear.</li>
 * </ul>
 * Pure; the caller supplies the tick.
 */
public final class SoundMixer {

    /** What to do with a cue. */
    public enum Verdict { PLAY, PLAY_AND_DUCK, SKIP }

    static final int GAMEPLAY_PER_TICK = 4;
    static final int AMBIENT_PER_TICK = 1;
    static final int COSMETIC_PER_TICK = 2;
    static final int MAX_DUCK_TICKS = 40;

    private static final class Mix {
        long tick = Long.MIN_VALUE;
        int gameplay;
        int ambient;
        int cosmetic;
        final Map<String, Integer> ids = new HashMap<>();
        long duckUntil = Long.MIN_VALUE;
        final Set<String> ambientPlaying = new HashSet<>();
    }

    private final Map<UUID, Mix> mixes = new HashMap<>();

    /** Decides whether {@code id} plays for this player at {@code tick}. */
    public Verdict admit(UUID player, String id, SoundCue cue, long tick) {
        Mix mix = mixes.computeIfAbsent(player, k -> new Mix());
        if (mix.tick != tick) {
            mix.tick = tick;
            mix.gameplay = 0;
            mix.ambient = 0;
            mix.cosmetic = 0;
            mix.ids.clear();
        }
        int same = mix.ids.getOrDefault(id, 0);
        SoundCue.Priority p = cue.priority();
        if (same >= (p == SoundCue.Priority.CRITICAL ? 2 : 1)) {
            return Verdict.SKIP;
        }
        boolean ducked = tick < mix.duckUntil;
        switch (p) {
            case CRITICAL -> {
                mix.ids.put(id, same + 1);
                mix.duckUntil = Math.max(mix.duckUntil, tick + Math.min(MAX_DUCK_TICKS, Math.max(6, cue.durationTicks())));
                return Verdict.PLAY_AND_DUCK;
            }
            case IMPORTANT -> {
                if (mix.gameplay >= GAMEPLAY_PER_TICK) {
                    return Verdict.SKIP;
                }
                mix.gameplay++;
            }
            case AMBIENT -> {
                if (ducked || mix.ambient >= AMBIENT_PER_TICK) {
                    return Verdict.SKIP;
                }
                mix.ambient++;
                mix.ambientPlaying.add(id);
            }
            case COSMETIC -> {
                if (ducked || mix.cosmetic >= COSMETIC_PER_TICK) {
                    return Verdict.SKIP;
                }
                mix.cosmetic++;
            }
            default -> throw new IllegalStateException();
        }
        mix.ids.put(id, same + 1);
        return Verdict.PLAY;
    }

    /** Ambient cues that were started for this player and should be stopped when ducking. */
    public Set<String> takeAmbient(UUID player) {
        Mix mix = mixes.get(player);
        if (mix == null || mix.ambientPlaying.isEmpty()) {
            return Set.of();
        }
        Set<String> out = Set.copyOf(mix.ambientPlaying);
        mix.ambientPlaying.clear();
        return out;
    }

    public void forget(UUID player) {
        mixes.remove(player);
    }

    /** Drops players not heard from for a while (bounded memory). */
    public void prune(long tick) {
        Iterator<Map.Entry<UUID, Mix>> it = mixes.entrySet().iterator();
        while (it.hasNext()) {
            Mix mix = it.next().getValue();
            if (mix.tick < tick - 1200 && mix.duckUntil < tick) {
                it.remove();
            }
        }
    }

    public int tracked() {
        return mixes.size();
    }
}
