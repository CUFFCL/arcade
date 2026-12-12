package com.cuffcl.arcade.cinematic;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.scheduler.EventScheduler;
import com.cuffcl.arcade.session.GameSession;
import com.cuffcl.arcade.session.SessionOptions;
import com.cuffcl.arcade.state.GameState;
import com.cuffcl.arcade.support.ArcadeTestBase;
import com.cuffcl.arcade.support.GameArenas;
import com.cuffcl.arcade.util.MathUtil;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

/**
 * Every intro is checked as a timeline, the things bots cannot judge: total length per game type,
 * how long each caption stays readable before the next text replaces it, the closing instruction
 * card, and how fast the camera moves and turns between keyframes (cuts excepted).
 */
class IntroTimelineTest extends ArcadeTestBase {

    /**
     * Intro length in ticks (without the shared 15-tick pre-roll), as [min, max]: simple games 6-8 s,
     * games with more to show 7.5-10 s, Simon 12-14 s.
     */
    static final Map<String, int[]> LENGTH = Map.ofEntries(
            Map.entry("hot_potato", new int[] {120, 160}),
            Map.entry("balley", new int[] {120, 160}),
            Map.entry("beacon_blitz", new int[] {120, 160}),
            Map.entry("core_collapse", new int[] {120, 160}),
            Map.entry("meteor_panic", new int[] {120, 160}),
            Map.entry("time_bomb", new int[] {120, 160}),
            Map.entry("pulse_tiles", new int[] {150, 200}),
            Map.entry("hexfall", new int[] {150, 200}),
            Map.entry("void_gaze", new int[] {150, 200}),
            Map.entry("rift_run", new int[] {150, 200}),
            Map.entry("simon_says", new int[] {240, 280}));

    /** Ticks any text must stay before other text may replace it. */
    static final int READABLE = 34;
    /** Average camera speed limits between keyframes (blocks and degrees per tick). */
    static final double MAX_MOVE = 0.55;
    static final double MAX_TURN = 5.0;

    @ParameterizedTest
    @ValueSource(strings = {"hot_potato", "balley", "pulse_tiles", "hexfall", "beacon_blitz", "core_collapse",
            "meteor_panic", "simon_says", "void_gaze", "rift_run", "time_bomb"})
    void introIsReadableAndCalm(String gameId) {
        Arena arena = GameArenas.build(gameId, arenaWorld, 0, 64, 0);
        core.arenas().put(arena);
        List<PlayerMock> players = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            PlayerMock p = server.addPlayer("I" + i);
            p.teleport(homeSpot(3.5 + i, 64, 3.5));
            players.add(p);
        }
        EventScheduler.StartResult result = plugin.scheduler().startNow(gameId, arena.id(),
                new SessionOptions(false, 3, "test"));
        assertTrue(result.ok(), result.errorKey());
        GameSession session = result.session();
        players.forEach(session::join);
        waitForState(session, GameState.LOADING, 1500);
        CinematicScript s = session.game().introCinematic();
        session.stop(GameSession.StopReason.ADMIN);
        waitUntil(() -> session.state() == GameState.CLOSED, 600);

        int[] range = LENGTH.get(gameId);
        StringBuilder report = new StringBuilder(gameId + " " + s.durationTicks() + " ticks:");
        for (CinematicScript.Marker m : s.markers()) {
            report.append(' ').append(m.kind()).append('@').append(m.tick()).append(m.length() > 0 ? "+" + m.length() : "");
        }
        System.out.println(report);
        assertTrue(s.durationTicks() >= range[0] && s.durationTicks() <= range[1],
                gameId + " lasts " + s.durationTicks() + " ticks, wanted " + range[0] + "-" + range[1] + ": " + report);

        // text: every caption stays readable until the next text, and the instruction card closes the intro
        List<CinematicScript.Marker> texts = s.markers().stream()
                .filter(m -> m.kind() == CinematicScript.Marker.Kind.CAPTION
                        || m.kind() == CinematicScript.Marker.Kind.INSTRUCTION).toList();
        assertTrue(!texts.isEmpty() && texts.get(texts.size() - 1).kind() == CinematicScript.Marker.Kind.INSTRUCTION,
                gameId + " ends on the instruction card");
        for (int i = 0; i + 1 < texts.size(); i++) {
            CinematicScript.Marker a = texts.get(i);
            CinematicScript.Marker b = texts.get(i + 1);
            assertTrue(b.tick() - a.tick() >= READABLE, gameId + ": '" + a.label() + "' at " + a.tick()
                    + " is replaced by '" + b.label() + "' after " + (b.tick() - a.tick()) + " ticks");
            assertTrue(a.length() >= READABLE, gameId + ": '" + a.label() + "' stays " + a.length() + " ticks");
        }
        CinematicScript.Marker card = texts.get(texts.size() - 1);
        assertTrue(card.length() >= 40, gameId + ": instruction shown " + card.length() + " ticks");

        // camera: no snap or whip between keyframes except declared cuts
        List<Integer> cuts = s.markers().stream().filter(m -> m.kind() == CinematicScript.Marker.Kind.CUT)
                .map(CinematicScript.Marker::tick).toList();
        List<CinematicScript.Keyframe> k = s.keyframes();
        for (int i = 0; i + 1 < k.size(); i++) {
            CinematicScript.Keyframe a = k.get(i);
            CinematicScript.Keyframe b = k.get(i + 1);
            int span = b.tick() - a.tick();
            if (span <= 0 || cuts.contains(b.tick())) {
                continue;
            }
            double move = Math.sqrt(a.position().distanceSquared(b.position())) / span;
            double turn = Math.abs(MathUtil.wrapDegrees(b.yaw() - a.yaw())) / span;
            double tilt = Math.abs(b.pitch() - a.pitch()) / span;
            assertTrue(move <= MAX_MOVE, gameId + ": camera moves " + String.format("%.2f", move)
                    + " blocks/tick between ticks " + a.tick() + " and " + b.tick());
            assertTrue(turn <= MAX_TURN && tilt <= MAX_TURN, gameId + ": camera turns " + String.format("%.1f", turn)
                    + " deg/tick (tilt " + String.format("%.1f", tilt) + ") between ticks " + a.tick() + " and " + b.tick());
        }
        assertTrue(k.get(0).tick() == 0, gameId + ": the first shot is set at tick 0");
        // real client, Void Gaze: a shot pulled back behind a player sat inside the cover wall, the screen all stone
        for (int t = 0; t <= s.durationTicks(); t += 2) {
            CinematicScript.Pose pose = s.poseAt(t);
            assertFalse(arenaWorld.getBlockAt((int) Math.floor(pose.position().x()), (int) Math.floor(pose.position().y()),
                    (int) Math.floor(pose.position().z())).getType().isOccluding(),
                    gameId + ": the camera is inside a block at tick " + t + " " + pose.position());
        }
    }
}
