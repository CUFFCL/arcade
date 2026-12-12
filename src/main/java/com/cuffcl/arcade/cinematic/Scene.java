package com.cuffcl.arcade.cinematic;

import com.cuffcl.arcade.fx.SoundIds;
import com.cuffcl.arcade.game.GameContext;
import com.cuffcl.arcade.session.SessionHud;
import com.cuffcl.arcade.util.MathUtil;
import com.cuffcl.arcade.util.Vec3;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Material;

/**
 * Builds a game's own intro: camera shots (smooth moves and cuts) relative to the arena centre,
 * timed cues that animate props and actors, and the one-line instruction. Every intro shares the
 * same ending - the game title with its instruction - so the countdown that follows repeats the
 * line players have just seen.
 */
public final class Scene {

    /**
     * Ticks the closing title card with the instruction is held before the cinematic ends. The
     * countdown that follows keeps the same line on screen for another five seconds.
     */
    public static final int INSTRUCTION_HOLD = 40;
    /** Closest the camera comes to a block between it and what it looks at. */
    static final double CAMERA_MARGIN = 0.6;

    private final GameContext ctx;
    private final Vec3 c;
    /** Camera shots as (tick, position, look target); turned into keyframes in {@link #finish}. */
    private record Shot(int tick, Vec3 pos, Vec3 look) { }

    private final List<Shot> shots = new ArrayList<>();
    private final List<CinematicScript.Cue> cues = new ArrayList<>();
    private final List<CinematicScript.Marker> markers = new ArrayList<>();

    public Scene(GameContext ctx) {
        this.ctx = ctx;
        Location center = ctx.center();
        this.c = new Vec3(center.getX(), center.getY(), center.getZ());
    }

    /** A point relative to the arena centre (x east, y up, z south). */
    public Vec3 at(double dx, double dy, double dz) {
        return c.add(dx, dy, dz);
    }

    /** A point on a circle around the centre: {@code degrees} from east towards south. */
    public Vec3 around(double degrees, double radius, double dy) {
        double a = Math.toRadians(degrees);
        return c.add(Math.cos(a) * radius, dy, Math.sin(a) * radius);
    }

    public Location loc(Vec3 v) {
        return new Location(ctx.world(), v.x(), v.y(), v.z());
    }

    /** Camera at {@code pos} looking at {@code look} at the given tick; poses in between are eased. */
    public Scene camera(int tick, Vec3 pos, Vec3 look) {
        shots.add(new Shot(tick, pos, look));
        return this;
    }

    /** A hard cut: the previous shot holds until {@code tick - 1}, the new one starts at {@code tick}. */
    public Scene cut(int tick, Vec3 pos, Vec3 look) {
        if (!shots.isEmpty() && tick > 0) {
            Shot last = shots.get(shots.size() - 1);
            if (last.tick() < tick - 1) {
                shots.add(new Shot(tick - 1, last.pos(), last.look()));
            }
        }
        markers.add(new CinematicScript.Marker(CinematicScript.Marker.Kind.CUT, tick, 0, ""));
        return camera(tick, pos, look);
    }

    /** Records a caption that a cue shows itself (for example as the subtitle of a title). */
    public Scene shownCaption(int tick, String key, int stay) {
        markers.add(new CinematicScript.Marker(CinematicScript.Marker.Kind.CAPTION, tick, stay, key));
        return this;
    }

    /** Notes an example beat (for the timeline checks and QA). */
    public Scene beat(int tick, String what) {
        markers.add(new CinematicScript.Marker(CinematicScript.Marker.Kind.BEAT, tick, 0, what));
        return this;
    }

    /** A slow orbit around {@code look} between two ticks. */
    public Scene orbit(int from, int to, Vec3 look, double radius, double startDeg, double sweepDeg, double height) {
        int steps = Math.max(1, (to - from) / 10);
        for (int i = 0; i <= steps; i++) {
            double p = i / (double) steps;
            double a = Math.toRadians(startDeg + sweepDeg * p);
            Vec3 pos = look.add(Math.cos(a) * radius, height, Math.sin(a) * radius);
            camera(from + (int) Math.round((to - from) * p), pos, look);
        }
        return this;
    }

    public Scene cue(int tick, Consumer<CinematicStage> action) {
        cues.add(new CinematicScript.Cue(tick, action));
        return this;
    }

    /** Runs {@code action} with the scene tick every {@code step} ticks from {@code from} to {@code to}. */
    public Scene during(int from, int to, int step, BiConsumer<CinematicStage, Integer> action) {
        for (int t = from; t <= to; t += Math.max(1, step)) {
            int tick = t;
            cue(t, stage -> action.accept(stage, tick));
        }
        return this;
    }

    public GameContext ctx() {
        return ctx;
    }

    public Scene sound(int tick, String soundId) {
        return cue(tick, stage -> ctx.sounds().play(stage.audience(), soundId));
    }

    /** A caption under the screen centre explaining the step being shown (message key under the game). */
    public Scene caption(int tick, String key, int stay) {
        markers.add(new CinematicScript.Marker(CinematicScript.Marker.Kind.CAPTION, tick, stay, key));
        return cue(tick, stage -> SessionHud.title(stage.audience(), Component.empty(), ctx.message(key), 6, stay, 8));
    }

    /**
     * Ends the intro: the game title with the instruction line at {@code tick}, held for
     * {@link #INSTRUCTION_HOLD} ticks. Returns the finished script.
     */
    public CinematicScript finish(int tick) {
        cue(tick, stage -> {
            SessionHud.title(stage.audience(), ctx.message("title"), ctx.message("instruction"), 8,
                    INSTRUCTION_HOLD - 10, 10);
            ctx.sounds().play(stage.audience(), SoundIds.CINEMATIC_STINGER);
        });
        cue(0, stage -> ctx.sounds().play(stage.audience(), SoundIds.CINEMATIC_START));
        markers.add(new CinematicScript.Marker(CinematicScript.Marker.Kind.INSTRUCTION, tick, INSTRUCTION_HOLD, "instruction"));
        List<CinematicScript.Keyframe> frames = new ArrayList<>();
        for (Shot shot : shots) {
            Vec3 pos = clearView(shot.look(), shot.pos());
            frames.add(new CinematicScript.Keyframe(shot.tick(), pos, (float) MathUtil.yawTowards(pos, shot.look()),
                    (float) MathUtil.pitchTowards(pos, shot.look())));
        }
        int duration = tick + INSTRUCTION_HOLD;
        List<Integer> cuts = new ArrayList<>();
        frames = routeAroundWalls(frames, duration, this::solidAround, cuts);
        for (int cut : cuts) {
            markers.add(new CinematicScript.Marker(CinematicScript.Marker.Kind.CUT, cut, 0, ""));
        }
        return new CinematicScript(duration, frames, cues, markers);
    }

    /** Answers whether a camera at this spot would be in or against something solid. */
    @FunctionalInterface
    public interface SolidAt {
        boolean at(double x, double y, double z);
    }

    /**
     * The ends of a shot can be clear while the way between them is not: on a real map a pan went through a
     * pillar for a second, the screen all stone. The camera path is walked tick by tick, and every stretch inside
     * something solid becomes a cut across it: the camera jumps to where the path comes out and waits there.
     *
     * @param cuts receives the tick of every cut added
     */
    public static List<CinematicScript.Keyframe> routeAroundWalls(List<CinematicScript.Keyframe> frames, int duration,
                                                                  SolidAt solid, List<Integer> cuts) {
        if (frames.size() < 2) {
            return frames;
        }
        CinematicScript script = new CinematicScript(duration, frames, List.of(), List.of());
        int last = frames.get(frames.size() - 1).tick();
        List<CinematicScript.Keyframe> out = new ArrayList<>();
        int tick = frames.get(0).tick();
        int kept = 0;
        while (tick <= last) {
            Vec3 at = script.poseAt(tick).position();
            if (!solid.at(at.x(), at.y(), at.z())) {
                tick++;
                continue;
            }
            int exit = tick;
            while (exit < last) {
                Vec3 p = script.poseAt(exit + 1).position();
                if (!solid.at(p.x(), p.y(), p.z())) {
                    break;
                }
                exit++;
            }
            if (exit >= last) {
                break; // never comes out: the shot's own end is inside; nothing better to jump to
            }
            while (kept < frames.size() && frames.get(kept).tick() < tick) {
                out.add(frames.get(kept++));
            }
            while (kept < frames.size() && frames.get(kept).tick() <= exit + 1) {
                kept++;
            }
            if (tick > 0) {
                out.add(keyframe(tick - 1, script.poseAt(tick - 1)));
            }
            CinematicScript.Pose after = script.poseAt(exit + 1);
            out.add(keyframe(tick, after));
            out.add(keyframe(exit + 1, after));
            cuts.add(tick);
            tick = exit + 2;
        }
        if (cuts.isEmpty()) {
            return frames;
        }
        while (kept < frames.size()) {
            out.add(frames.get(kept++));
        }
        List<CinematicScript.Keyframe> ordered = new ArrayList<>();
        for (CinematicScript.Keyframe k : out) {
            if (ordered.isEmpty() || ordered.get(ordered.size() - 1).tick() < k.tick()) {
                ordered.add(k);
            }
        }
        return ordered;
    }

    private static CinematicScript.Keyframe keyframe(int tick, CinematicScript.Pose pose) {
        return new CinematicScript.Keyframe(tick, pose.position(), pose.yaw(), pose.pitch());
    }

    /** Solid within a fifth of a block: the view starts showing what is behind a wall that close. */
    private boolean solidAround(double x, double y, double z) {
        if (ctx.world() == null) {
            return false;
        }
        for (double dx : new double[] {-0.2, 0.2}) {
            for (double dy : new double[] {-0.2, 0.2}) {
                for (double dz : new double[] {-0.2, 0.2}) {
                    if (solid((int) Math.floor(x + dx), (int) Math.floor(y + dy), (int) Math.floor(z + dz))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * Keeps the camera out of walls and with a clear view: walking from the subject towards the
     * planned camera position, the camera stops {@link #CAMERA_MARGIN} short of the first solid block.
     * Enclosed arenas therefore pull the camera inside; open ones leave it where it was planned.
     */
    Vec3 clearView(Vec3 look, Vec3 pos) {
        Vec3 d = pos.subtract(look);
        double length = d.length();
        if (length < 0.5 || ctx.world() == null) {
            return pos;
        }
        Vec3 dir = d.multiply(1 / length);
        double free = length;
        for (double s = 0.75; s <= length + 0.3; s += 0.25) {
            Vec3 p = look.add(dir.multiply(Math.min(s, length + 0.3)));
            if (solid((int) Math.floor(p.x()), (int) Math.floor(p.y()), (int) Math.floor(p.z()))) {
                free = Math.max(0.75, s - CAMERA_MARGIN);
                break;
            }
        }
        return free >= length ? pos : look.add(dir.multiply(free));
    }

    private boolean solid(int x, int y, int z) {
        Material m = ctx.world().getBlockAt(x, y, z).getType();
        return m.isSolid() || m.isOccluding();
    }
}
