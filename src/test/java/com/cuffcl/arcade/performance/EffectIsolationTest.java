package com.cuffcl.arcade.performance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.fx.PerformanceGovernor;
import com.cuffcl.arcade.scheduler.EventScheduler;
import com.cuffcl.arcade.session.GameSession;
import com.cuffcl.arcade.session.SessionOptions;
import com.cuffcl.arcade.state.GameState;
import com.cuffcl.arcade.support.ArcadeTestBase;
import com.cuffcl.arcade.support.GameArenas;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.title.Title;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

/**
 * Players who are not in a match get none of it: no particles, sounds, titles, action bars, boss bars
 * or display entities, even when they stand right next to the arena. And the performance levels change
 * decoration only.
 */
class EffectIsolationTest extends ArcadeTestBase {

    /** A player that counts everything the server sends it. */
    static final class Recorder extends PlayerMock {
        final AtomicInteger particles = new AtomicInteger();
        final AtomicInteger titles = new AtomicInteger();
        final AtomicInteger bossBars = new AtomicInteger();

        Recorder(ServerMock server, String name) {
            super(server, name, UUID.randomUUID());
        }

        @Override
        public void spawnParticle(Particle particle, double x, double y, double z, int count, double ox, double oy, double oz,
                                  double extra) {
            particles.addAndGet(Math.max(1, count));
        }

        @Override
        public <T> void spawnParticle(Particle particle, double x, double y, double z, int count, double ox, double oy, double oz,
                                      double extra, T data) {
            particles.addAndGet(Math.max(1, count));
        }

        @Override
        public void showTitle(Title title) {
            titles.incrementAndGet();
        }

        @Override
        public void showBossBar(BossBar bar) {
            bossBars.incrementAndGet();
        }
    }

    static Stream<String> games() {
        return Stream.of("hot_potato", "balley", "pulse_tiles", "hexfall", "beacon_blitz", "core_collapse", "meteor_panic",
                "simon_says", "void_gaze", "rift_run", "time_bomb");
    }

    @AfterEach
    void resetGovernor() {
        PerformanceGovernor.install(new PerformanceGovernor(PerformanceGovernor.Settings.defaults(), () -> 0));
    }

    @ParameterizedTest
    @MethodSource("games")
    void nobodyOutsideTheMatchReceivesAnyOfIt(String gameId) {
        Arena arena = GameArenas.build(gameId, arenaWorld, 300, 64, 300);
        core.arenas().put(arena);
        List<Recorder> players = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            Recorder r = new Recorder(server, "In" + i);
            server.addPlayer(r);
            r.teleport(homeSpot(20.5 + i, 64, 20.5));
            players.add(r);
        }
        Recorder elsewhere = new Recorder(server, "Builder");
        server.addPlayer(elsewhere);
        elsewhere.teleport(homeSpot(30.5, 64, 30.5));
        Recorder nextToArena = new Recorder(server, "Visitor");
        server.addPlayer(nextToArena);
        EventScheduler.StartResult result = plugin.scheduler().startNow(gameId, arena.id(), new SessionOptions(false, 3, "test"));
        assertTrue(result.ok(), result.errorKey());
        GameSession session = result.session();
        players.forEach(session::join);
        // someone who did not join, standing in the arena world a few blocks from the centre
        nextToArena.teleport(new Location(arenaWorld, 304.5, 64, 300.5));
        int elsewhereSoundsBefore = elsewhere.getHeardSounds().size();
        int visitorSoundsBefore = nextToArena.getHeardSounds().size();
        waitForState(session, GameState.RUNNING, 1500);
        server.getScheduler().performTicks(200);
        List<Entity> displays = new ArrayList<>(arenaWorld.getEntitiesByClass(Display.class));
        for (Recorder outsider : List.of(elsewhere, nextToArena)) {
            assertEquals(0, outsider.particles.get(), outsider.getName() + " saw particles");
            assertEquals(0, outsider.titles.get(), outsider.getName() + " saw titles");
            assertEquals(0, outsider.bossBars.get(), outsider.getName() + " saw boss bars");
            for (Entity display : displays) {
                // Paper shows an entity that is hidden by default only to players it was shown to (the viewers);
                // the test server's canSee() does not model that flag, so the flag itself is checked
                assertTrue(!display.isVisibleByDefault(), "a match display entity is visible to everyone");
            }
        }
        assertEquals(elsewhereSoundsBefore, elsewhere.getHeardSounds().size(), "a player elsewhere heard match sounds");
        assertEquals(visitorSoundsBefore, nextToArena.getHeardSounds().size(), "the visitor heard match sounds");
        int seen = players.stream().mapToInt(p -> p.titles.get() + p.bossBars.get()).sum();
        assertTrue(seen > 0, "the participants did get the match's titles and bars: the recorder works");
        session.stop(GameSession.StopReason.ADMIN);
        waitUntil(() -> session.state() == GameState.CLOSED, 800);
    }

    @Test
    void profilesScaleOnlyDecoration() {
        PerformanceGovernor low = new PerformanceGovernor(new PerformanceGovernor.Settings(PerformanceGovernor.Level.LOW, false, 40, 25,
                10, 60), () -> 0);
        PerformanceGovernor high = new PerformanceGovernor(new PerformanceGovernor.Settings(PerformanceGovernor.Level.HIGH, false, 40,
                25, 10, 60), () -> 0);
        assertEquals(100, high.cosmetic(100));
        assertEquals(35, low.cosmetic(100));
        assertEquals(1, low.cosmetic(1), "something stays visible");
        assertTrue(!low.cosmeticSounds() && high.cosmeticSounds());
        assertEquals(PerformanceGovernor.Level.BALANCED, core.settings().performance().profile(), "the default favours a smooth server");
    }

    @Test
    void underSustainedLoadItStepsDownAndRecoversWithoutFlickering() {
        double[] mspt = {10};
        PerformanceGovernor g = new PerformanceGovernor(new PerformanceGovernor.Settings(PerformanceGovernor.Level.HIGH, true, 40, 25,
                5, 30), () -> mspt[0]);
        mspt[0] = 45;
        for (int i = 0; i < 4; i++) {
            assertEquals(PerformanceGovernor.Level.HIGH, g.sample(), "a short spike changes nothing");
        }
        assertEquals(PerformanceGovernor.Level.BALANCED, g.sample(), "five seconds over: one step down");
        for (int i = 0; i < 29; i++) {
            assertEquals(PerformanceGovernor.Level.BALANCED, g.sample(), "held after a change");
        }
        for (int i = 0; i < 10; i++) {
            g.sample();
        }
        assertEquals(PerformanceGovernor.Level.LOW, g.level());
        mspt[0] = 30;
        for (int i = 0; i < 100; i++) {
            assertEquals(PerformanceGovernor.Level.LOW, g.sample(), "between the thresholds: stays");
        }
        mspt[0] = 10;
        for (int i = 0; i < 9; i++) {
            g.sample();
        }
        assertEquals(PerformanceGovernor.Level.LOW, g.level(), "recovery takes twice as long");
        g.sample();
        assertEquals(PerformanceGovernor.Level.BALANCED, g.level());
        for (int i = 0; i < 200; i++) {
            g.sample();
        }
        assertEquals(PerformanceGovernor.Level.HIGH, g.level(), "back to the configured level, never above");
        int changes = g.changes();
        mspt[0] = 39;
        for (int i = 0; i < 200; i++) {
            g.sample();
        }
        assertEquals(changes, g.changes(), "a steady load just under the line never flickers");
    }

    @Test
    void aBrokenTickTimeReadingNeverChangesAnything() {
        PerformanceGovernor g = new PerformanceGovernor(new PerformanceGovernor.Settings(PerformanceGovernor.Level.HIGH, true, 40, 25,
                1, 10), () -> {
                    throw new UnsupportedOperationException("not on this server");
                });
        for (int i = 0; i < 50; i++) {
            g.sample();
        }
        assertEquals(PerformanceGovernor.Level.HIGH, g.level());
    }
}
