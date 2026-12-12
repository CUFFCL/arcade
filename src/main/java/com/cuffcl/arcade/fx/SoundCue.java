package com.cuffcl.arcade.fx;

import java.util.List;
import net.kyori.adventure.key.Key;

/**
 * A logical sound: an optional custom resource-pack sound and a vanilla fallback that is played
 * whenever the custom one cannot be (pack disabled, declined or failed, key missing).
 *
 * @param fallback      vanilla sound key, always available
 * @param volume        volume (also sets the audible distance of positional sounds: 16 blocks x volume)
 * @param pitch         pitch of the fallback
 * @param packSound     custom resource-pack sound key ({@code arcade:<folder>.<name>}) or {@code null}
 * @param durationTicks audible length, used to sequence voice lines (the pack's real length wins)
 * @param priority      CRITICAL cues always play; IMPORTANT ones also on LOW effects; COSMETIC ones
 *                      only on NORMAL/HIGH and never when the player turned sounds off
 * @param enabled       false silences the cue entirely (configurable per cue)
 * @param positional    whether callers that know a location should play it there (with distance)
 * @param variants      further custom keys picked at random instead of {@code packSound}
 * @param delayTicks    configured delay before the cue plays
 * @param packPitch     pitch of the custom sound (custom audio is normally authored at 1.0)
 */
public record SoundCue(Key fallback, float volume, float pitch, Key packSound, int durationTicks, Priority priority,
                       boolean enabled, boolean positional, List<Key> variants, int delayTicks, float packPitch) {

    /**
     * How essential a cue is: CRITICAL gameplay information, IMPORTANT (gameplay) feedback, AMBIENT
     * atmosphere that critical cues duck, COSMETIC decoration. In sounds.yml GAMEPLAY is accepted as
     * another name for IMPORTANT.
     */
    public enum Priority { CRITICAL, IMPORTANT, AMBIENT, COSMETIC }

    public SoundCue {
        variants = variants == null ? List.of() : List.copyOf(variants);
    }

    /** The earlier shape (fallback, volume, pitch, pack, duration, critical). */
    public SoundCue(Key fallback, float volume, float pitch, Key packSound, int durationTicks, boolean critical) {
        this(fallback, volume, pitch, packSound, durationTicks, critical ? Priority.CRITICAL : Priority.IMPORTANT,
                true, true, List.of(), 0, 1.0f);
    }

    /** Important feedback with a vanilla sound. */
    public static SoundCue of(String key, float volume, float pitch) {
        return new SoundCue(Key.key(key), volume, pitch, null, 10, false);
    }

    /** A gameplay-critical cue: plays for everyone, whatever their sound or effects settings. */
    public static SoundCue critical(String key, float volume, float pitch) {
        return new SoundCue(Key.key(key), volume, pitch, null, 10, true);
    }

    /** Atmosphere (drones, room tone): ducked under critical cues, dropped on LOW effects. */
    public static SoundCue ambient(String key, float volume, float pitch) {
        return of(key, volume, pitch).withPriority(Priority.AMBIENT);
    }

    /** Decoration only: dropped on LOW effects and when the player turned sounds off. */
    public static SoundCue cosmetic(String key, float volume, float pitch) {
        return of(key, volume, pitch).withPriority(Priority.COSMETIC);
    }

    public boolean critical() {
        return priority == Priority.CRITICAL;
    }

    public SoundCue withPack(String packKey, int duration) {
        return new SoundCue(fallback, volume, pitch, Key.key(packKey), duration, priority, enabled, positional, variants,
                delayTicks, packPitch);
    }

    /** Custom sound {@code arcade:<event>} with a length the pack index will refine. */
    public SoundCue custom(String event) {
        return withPack("arcade:" + event, durationTicks);
    }

    public SoundCue withPriority(Priority value) {
        return new SoundCue(fallback, volume, pitch, packSound, durationTicks, value, enabled, positional, variants,
                delayTicks, packPitch);
    }
}
