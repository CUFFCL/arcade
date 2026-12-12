package com.cuffcl.arcade.cinematic;

import com.cuffcl.arcade.fx.SoundIds;
import com.cuffcl.arcade.game.GameContext;
import com.cuffcl.arcade.session.SessionHud;
import com.cuffcl.arcade.util.MathUtil;
import com.cuffcl.arcade.util.Vec3;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;

/** Builders for common intro camera moves. */
public final class IntroCinematics {

    /**
     * Orbit around the arena centre.
     *
     * @param durationTicks total length
     * @param startAngle    start angle in degrees
     * @param sweep         degrees travelled during the shot
     * @param radiusFactor  orbit radius as a fraction of the arena's inner radius
     * @param startHeight   camera height above the centre at the start
     * @param endHeight     camera height above the centre at the end
     * @param lookHeight    height above the centre the camera looks at
     */
    public record OrbitSpec(int durationTicks, double startAngle, double sweep, double radiusFactor,
                            double startHeight, double endHeight, double lookHeight) {
        public static OrbitSpec defaults() {
            return new OrbitSpec(120, 200, 110, 0.95, 9, 5, 1.5);
        }
    }

    private static final int KEYFRAME_SPACING = 10;

    private IntroCinematics() {
    }

    public static CinematicScript orbit(GameContext ctx, OrbitSpec spec) {
        Location center = ctx.center();
        Vec3 c = new Vec3(center.getX(), center.getY(), center.getZ());
        double radius = Math.max(6, ctx.arena().innerRadius() * spec.radiusFactor());
        Vec3 look = c.add(0, spec.lookHeight(), 0);
        List<CinematicScript.Keyframe> frames = new ArrayList<>();
        for (int t = 0; t <= spec.durationTicks(); t += KEYFRAME_SPACING) {
            double progress = t / (double) spec.durationTicks();
            double angle = Math.toRadians(spec.startAngle() + spec.sweep() * progress);
            double height = MathUtil.lerp(spec.startHeight(), spec.endHeight(), progress);
            Vec3 pos = c.add(Math.cos(angle) * radius, height, Math.sin(angle) * radius);
            frames.add(new CinematicScript.Keyframe(t, pos,
                    (float) MathUtil.yawTowards(pos, look), (float) MathUtil.pitchTowards(pos, look)));
        }
        List<CinematicScript.Cue> cues = new ArrayList<>();
        cues.add(new CinematicScript.Cue(0, stage ->
                stage.ctx().sounds().play(stage.audience(), SoundIds.CINEMATIC_WHOOSH)));
        cues.add(new CinematicScript.Cue(12, stage -> titleCard(stage)));
        cues.add(new CinematicScript.Cue(Math.max(20, spec.durationTicks() - 40), stage ->
                stage.ctx().sounds().play(stage.audience(), SoundIds.CINEMATIC_STINGER)));
        return new CinematicScript(spec.durationTicks(), frames, cues);
    }

    /** Big game title with tagline for the whole audience. */
    public static void titleCard(CinematicStage stage) {
        GameContext ctx = stage.ctx();
        Component title = ctx.message("title");
        Component subtitle = ctx.message("tagline");
        SessionHud.title(stage.audience(), title, subtitle, 8, 60, 12);
    }
}
