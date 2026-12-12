package com.cuffcl.arcade.performance;

import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.cinematic.CinematicPreference;
import com.cuffcl.arcade.game.ColorZone;
import com.cuffcl.arcade.game.games.balley.BalleyField;
import com.cuffcl.arcade.game.games.balley.BalleyTuning;
import com.cuffcl.arcade.game.games.hotpotato.HotPotatoTuning;
import com.cuffcl.arcade.game.games.hotpotato.PotatoRules;
import com.cuffcl.arcade.game.games.simonsays.challenge.Capability;
import com.cuffcl.arcade.game.games.simonsays.challenge.GenContext;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonChallengeGenerator;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonPhase;
import com.cuffcl.arcade.game.games.voidgaze.BlockSight;
import com.cuffcl.arcade.scheduler.EventScheduler;
import com.cuffcl.arcade.session.GameSession;
import com.cuffcl.arcade.session.SessionOptions;
import com.cuffcl.arcade.state.GameState;
import com.cuffcl.arcade.support.ArcadeTestBase;
import com.cuffcl.arcade.support.GameArenas;
import com.cuffcl.arcade.util.Vec3;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.event.HandlerList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Simulated lobbies of 10, 25, 50 and 100 players. Verifies bounded entity, task and particle
 * counts, that sessions leave no listeners, tasks or entities behind, and that the pure engines
 * stay cheap at scale. Measured numbers are printed for docs/TESTING.md.
 */
class LoadSimulationTest extends ArcadeTestBase {

    @ParameterizedTest
    @ValueSource(ints = {10, 25, 50, 100})
    void sessionResourcesStayBoundedAtScale(int playerCount) {
        int listenersBefore = HandlerList.getRegisteredListeners(plugin).size();
        List<PlayerMock> players = new ArrayList<>();
        for (int i = 0; i < playerCount; i++) {
            players.add(server.addPlayer("L" + i));
        }
        Arena arena = GameArenas.build("core_collapse", arenaWorld, 800, 65, 800);
        core.arenas().put(arena);
        for (PlayerMock p : players) {
            core.profiles().get(p).cinematics = CinematicPreference.OFF;
        }
        EventScheduler.StartResult result = plugin.scheduler().startNow("core_collapse", arena.id(),
                new SessionOptions(false, 3, "load"));
        GameSession session = result.session();
        for (PlayerMock p : players) {
            session.join(p);
        }
        waitForState(session, GameState.RUNNING, 1500);
        int maxEntities = 0;
        int maxTasks = 0;
        for (int t = 0; t < 400 && session.state().isPlaying(); t++) {
            server.getScheduler().performTicks(1);
            maxEntities = Math.max(maxEntities, session.entities().count());
            maxTasks = Math.max(maxTasks, session.tasks().activeCount());
        }
        assertTrue(maxEntities <= session.entities().capacity(), "display entities bounded: " + maxEntities);
        assertTrue(maxTasks < 50, "session tasks bounded: " + maxTasks);
        assertTrue(session.particleBudget().peak() <= session.particleBudget().perTick() * 3,
                "particles bounded (critical cues may exceed the cosmetic budget slightly): " + session.particleBudget().peak());
        System.out.printf("[load] players=%d avgTick=%.3fms maxTick=%.3fms entities<=%d tasks<=%d particlePeak=%d%n",
                playerCount, session.tickTimer().averageMillis(), session.tickTimer().maxMillis(), maxEntities, maxTasks,
                session.particleBudget().peak());
        session.stop(GameSession.StopReason.ADMIN);
        waitUntil(() -> session.state() == GameState.CLOSED, 400);
        assertEquals(0, session.entities().count());
        assertEquals(0, session.tasks().activeCount());
        assertEquals(listenersBefore, HandlerList.getRegisteredListeners(plugin).size(), "no listener leaks");
        assertEquals(0, core.sessions().boundPlayers());
    }

    @Test
    void enginesStayCheapWithHundredPlayers() {
        Map<UUID, Vec3> targets = new LinkedHashMap<>();
        Random r = new Random(1);
        for (int i = 0; i < 100; i++) {
            targets.put(UUID.randomUUID(), new Vec3(r.nextDouble() * 40 - 20, 65, r.nextDouble() * 40 - 20));
        }
        BalleyField field = new BalleyField(BalleyTuning.defaults(), new Random(2), new Vec3(0, 65, 0), 40);
        field.addBall(0);
        field.addBall(0);
        long start = System.nanoTime();
        for (long tick = 0; tick < 6000; tick++) {
            field.tick(tick, targets, id -> 2);
            assertTrue(field.activeBalls() <= 2);
        }
        double balleyMs = (System.nanoTime() - start) / 1_000_000.0 / 6000;

        PotatoRules potatoes = new PotatoRules(HotPotatoTuning.defaults());
        List<UUID> ids = new ArrayList<>(targets.keySet());
        for (int round = 1; round < 40; round++) {
            int count = PotatoRules.potatoCount(ids.size(), round, false, HotPotatoTuning.defaults());
            assertTrue(potatoes.startRound(ids, count, r).size() <= ids.size() * 0.34 + 1);
        }

        SimonChallengeGenerator generator = new SimonChallengeGenerator(3);
        GenContext ctx = new GenContext(SimonPhase.FOUR, EnumSet.allOf(Capability.class),
                List.of(ColorZone.RED, ColorZone.BLUE), null, 0, false,
                false, 60, 100);
        start = System.nanoTime();
        for (int i = 0; i < 10_000; i++) {
            generator.next(ctx);
        }
        double simonMs = (System.nanoTime() - start) / 1_000_000.0 / 10_000;
        System.out.printf("[load] balley 100 players: %.4f ms/tick, simon generation: %.4f ms/command%n", balleyMs, simonMs);
        assertTrue(balleyMs < 1.0, "Balley simulation must stay well under a millisecond per tick");
        assertTrue(simonMs < 1.0, "command generation is cheap");
    }

    @Test
    void voxelLineOfSightRespectsWalls() {
        BlockSight sight = new BlockSight(arenaWorld, 96);
        Vec3 eye = new Vec3(0.5, 80.5, 0.5);
        Vec3 target = new Vec3(10.5, 80.5, 0.5);
        assertTrue(sight.clear(eye, target));
        for (int y = 78; y <= 83; y++) {
            for (int z = -2; z <= 2; z++) {
                arenaWorld.getBlockAt(5, y, z).setType(Material.STONE);
            }
        }
        assertTrue(!sight.clear(eye, target), "a wall blocks sight");
        assertTrue(sight.clear(eye, new Vec3(0.5, 80.5, 10.5)), "other directions stay clear");
    }
}
