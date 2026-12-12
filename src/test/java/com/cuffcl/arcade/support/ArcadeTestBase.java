package com.cuffcl.arcade.support;

import com.cuffcl.arcade.ArcadeCore;
import com.cuffcl.arcade.ArcadePlugin;
import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.arena.ArenaDraft;
import com.cuffcl.arcade.arena.ArenaPoint;
import com.cuffcl.arcade.session.GameSession;
import com.cuffcl.arcade.state.GameState;
import com.cuffcl.arcade.util.Cuboid;
import io.papermc.paper.event.player.PlayerClientLoadedWorldEvent;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BooleanSupplier;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.world.WorldMock;

/** Boots a mocked server with the plugin enabled and an arena world. */
public abstract class ArcadeTestBase {

    protected ServerMock server;
    protected ArcadePlugin plugin;
    protected ArcadeCore core;
    protected WorldMock home;
    protected WorldMock arenaWorld;
    /**
     * Ticks each player's client takes to report the arena loaded after a teleport into it (default 1).
     * A negative value: that client never reports, as Paper's 60-tick timeout would then say.
     */
    protected final Map<String, Integer> clientLoadTicks = new HashMap<>();

    @BeforeEach
    protected void bootServer() {
        server = MockBukkit.mock(new ArcadeServerMock());
        home = server.addSimpleWorld("world");
        arenaWorld = server.addSimpleWorld("arcade");
        plugin = MockBukkit.load(ArcadePlugin.class);
        core = plugin.core();
        TestGames.SCRIPT.calls.clear();
        TestGames.SCRIPT.eliminateAtTick = 40;
        TestGames.SCRIPT.protectRegion = false;
        TestGames.SCRIPT.changeBlock = false;
        clientLoadTicks.clear();
        emulateClientLoading();
        awaitStorage();
    }

    /**
     * Like a vanilla client: after a teleport into another world it shows the loading screen and, once
     * the terrain is there, tells the server (Paper's PlayerClientLoadedWorldEvent). Paper reports a
     * client that never does so as a timeout after 60 ticks.
     */
    private void emulateClientLoading() {
        Plugin client = MockBukkit.createMockPlugin("ClientEmulator");
        Map<UUID, World> lastWorld = new HashMap<>();
        // MockBukkit teleports do not all fire events, so the "client" watches its own world each tick
        server.getScheduler().runTaskTimer(client, () -> {
            for (Player player : server.getOnlinePlayers()) {
                World now = player.getWorld();
                World before = lastWorld.put(player.getUniqueId(), now);
                if (before == null || before.equals(now)) {
                    continue;
                }
                int delay = clientLoadTicks.getOrDefault(player.getName(), 1);
                boolean timeout = delay < 0;
                server.getScheduler().runTaskLater(client, () -> {
                    if (player.isOnline() && player.getWorld().equals(now)) {
                        server.getPluginManager().callEvent(
                                new PlayerClientLoadedWorldEvent(player, timeout));
                    }
                }, timeout ? 60 : Math.max(1, delay));
            }
        }, 1, 1);
    }

    @AfterEach
    protected void stopServer() {
        MockBukkit.unmock();
    }

    protected void awaitStorage() {
        waitUntil(() -> !core.storage().describe().equals("starting"), 2500);
    }

    /** Registers the scripted test game. */
    protected void registerTestGame() {
        if (core.games().find(TestGames.ID).isEmpty()) {
            core.games().register(TestGames.definition());
            core.config().refreshGames();
        }
    }

    /** Creates, saves and returns an enabled arena for a game around the given centre. */
    protected Arena createArena(String id, String gameId, World world, int cx, int cy, int cz, int radius) {
        floor(world, cx, cy - 1, cz, radius);
        ArenaDraft draft = new ArenaDraft(id, gameId);
        draft.worldName(world.getName());
        draft.center(new ArenaPoint(cx + 0.5, cy, cz + 0.5, 0, 0));
        draft.bounds(new Cuboid(cx - radius, cy - 4, cz - radius, cx + radius, cy + 12, cz + radius));
        draft.spectator(new ArenaPoint(cx + 0.5, cy + 6, cz + 0.5, 0, 0));
        draft.enabled(true);
        Arena arena = draft.build().orElseThrow();
        core.arenas().put(arena);
        return arena;
    }

    protected static void floor(World world, int cx, int y, int cz, int radius) {
        for (int x = cx - radius; x <= cx + radius; x++) {
            for (int z = cz - radius; z <= cz + radius; z++) {
                world.getBlockAt(x, y, z).setType(Material.STONE);
                world.getBlockAt(x, y + 1, z).setType(Material.AIR);
                world.getBlockAt(x, y + 2, z).setType(Material.AIR);
            }
        }
    }

    /**
     * Ticks the server until the condition holds. Before every tick the plugin's queued background work
     * (disk writes, storage) is allowed to finish, as it would within a real server's 50 ms
     * tick, so a slow or busy machine cannot run the tick budget out while that work is still pending.
     * A short sleep per tick lets the plugin's wall-clock timers (client loading, for example) advance.
     */
    protected void waitUntil(BooleanSupplier condition, int maxTicks) {
        for (int i = 0; i < maxTicks; i++) {
            if (condition.getAsBoolean()) {
                return;
            }
            awaitPluginIo();
            server.getScheduler().performTicks(1);
            try {
                Thread.sleep(2);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return;
            }
        }
        if (!condition.getAsBoolean()) {
            throw new AssertionError("Condition not reached within " + maxTicks + " ticks");
        }
    }

    private List<ExecutorService> pluginExecutors;

    /**
     * Waits until every task queued so far on the plugin's background threads has run: the single-thread
     * executors held by the plugin, its core and their components (disk, storage, reward studio). On a
     * real server this work finishes within a 50 ms tick.
     */
    protected void awaitPluginIo() {
        if (pluginExecutors == null) {
            pluginExecutors = findExecutors();
        }
        try {
            for (ExecutorService executor : pluginExecutors) {
                if (!executor.isShutdown()) {
                    executor.submit(() -> { }).get(10, TimeUnit.SECONDS);
                }
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException | RejectedExecutionException ex) {
            throw new AssertionError("plugin background work did not finish", ex);
        }
    }

    /** Executors referenced by the plugin, the core, or one of their fields. */
    private List<ExecutorService> findExecutors() {
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        List<ExecutorService> found = new ArrayList<>();
        collectExecutors(plugin, 2, seen, found);
        collectExecutors(core, 2, seen, found);
        return found;
    }

    private static void collectExecutors(Object owner, int depth, Set<Object> seen, List<ExecutorService> found) {
        if (owner == null || !seen.add(owner) || !owner.getClass().getName().startsWith("com.cuffcl.arcade")) {
            return;
        }
        for (Class<?> type = owner.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) || field.getType().isPrimitive()) {
                    continue;
                }
                try {
                    field.setAccessible(true);
                    Object value = field.get(owner);
                    if (value instanceof ExecutorService executor) {
                        if (!found.contains(executor)) {
                            found.add(executor);
                        }
                    } else if (depth > 0) {
                        collectExecutors(value, depth - 1, seen, found);
                    }
                } catch (ReflectiveOperationException | RuntimeException ignored) {
                    // not readable: not one of ours
                }
            }
        }
    }

    protected void waitForState(GameSession session, GameState state, int maxTicks) {
        waitUntil(() -> session.state() == state, maxTicks);
    }

    protected Location homeSpot(double x, double y, double z) {
        return new Location(home, x, y, z, 45f, 10f);
    }
}
