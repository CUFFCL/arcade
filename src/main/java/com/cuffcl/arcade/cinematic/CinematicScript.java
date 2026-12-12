package com.cuffcl.arcade.cinematic;

import com.cuffcl.arcade.util.MathUtil;
import com.cuffcl.arcade.util.Vec3;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

/**
 * An in-engine intro: a camera path made of keyframes plus timed cues (titles, sounds, scene
 * objects). Camera poses between keyframes are eased so the motion is smooth.
 */
public record CinematicScript(int durationTicks, List<Keyframe> keyframes, List<Cue> cues, List<Marker> markers) {

    /**
     * A described moment of the timeline (captions, the instruction card, cuts, example beats), so
     * reading times and camera moves can be checked without playing the intro.
     */
    public record Marker(Kind kind, int tick, int length, String label) {
        public enum Kind { CAPTION, INSTRUCTION, CUT, BEAT }
    }

    public CinematicScript(int durationTicks, List<Keyframe> keyframes, List<Cue> cues) {
        this(durationTicks, keyframes, cues, List.of());
    }

    /** Camera pose at a tick, in world coordinates. */
    public record Keyframe(int tick, Vec3 position, float yaw, float pitch) { }

    /** A timed action executed once when the cinematic reaches its tick. */
    public record Cue(int tick, Consumer<CinematicStage> action) { }

    public record Pose(Vec3 position, float yaw, float pitch) { }

    public CinematicScript {
        if (durationTicks <= 0) {
            throw new IllegalArgumentException("Cinematic duration must be positive");
        }
        if (keyframes.isEmpty()) {
            throw new IllegalArgumentException("Cinematic needs at least one keyframe");
        }
        List<Keyframe> sortedFrames = new ArrayList<>(keyframes);
        sortedFrames.sort(Comparator.comparingInt(Keyframe::tick));
        keyframes = List.copyOf(sortedFrames);
        List<Cue> sortedCues = new ArrayList<>(cues);
        sortedCues.sort(Comparator.comparingInt(Cue::tick));
        cues = List.copyOf(sortedCues);
        List<Marker> sortedMarkers = new ArrayList<>(markers == null ? List.of() : markers);
        sortedMarkers.sort(Comparator.comparingInt(Marker::tick));
        markers = List.copyOf(sortedMarkers);
    }

    public CinematicScript withCue(int tick, Consumer<CinematicStage> action) {
        List<Cue> list = new ArrayList<>(cues);
        list.add(new Cue(tick, action));
        return new CinematicScript(durationTicks, keyframes, list, markers);
    }

    /** Smoothly interpolated camera pose for the given tick. */
    public Pose poseAt(int tick) {
        Keyframe first = keyframes.get(0);
        if (tick <= first.tick() || keyframes.size() == 1) {
            return new Pose(first.position(), first.yaw(), first.pitch());
        }
        for (int i = 1; i < keyframes.size(); i++) {
            Keyframe b = keyframes.get(i);
            if (tick <= b.tick()) {
                Keyframe a = keyframes.get(i - 1);
                double span = Math.max(1, b.tick() - a.tick());
                double t = smoothstep((tick - a.tick()) / span);
                Vec3 pos = Vec3.lerp(a.position(), b.position(), t);
                double yawDelta = MathUtil.wrapDegrees(b.yaw() - a.yaw());
                float yaw = (float) MathUtil.wrapDegrees(a.yaw() + yawDelta * t);
                float pitch = (float) MathUtil.lerp(a.pitch(), b.pitch(), t);
                return new Pose(pos, yaw, pitch);
            }
        }
        Keyframe last = keyframes.get(keyframes.size() - 1);
        return new Pose(last.position(), last.yaw(), last.pitch());
    }

    private static double smoothstep(double t) {
        double c = MathUtil.clamp(t, 0, 1);
        return c * c * (3 - 2 * c);
    }
}
