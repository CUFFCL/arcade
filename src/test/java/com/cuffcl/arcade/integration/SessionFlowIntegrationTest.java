package com.cuffcl.arcade.integration;

import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.scheduler.EventScheduler;
import com.cuffcl.arcade.session.GameSession;
import com.cuffcl.arcade.session.SessionOptions;
import com.cuffcl.arcade.state.GameState;
import com.cuffcl.arcade.support.ArcadeTestBase;
import com.cuffcl.arcade.support.TestGames;
import com.destroystokyo.paper.event.player.PlayerStartSpectatingEntityEvent;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SessionFlowIntegrationTest extends ArcadeTestBase {

    private GameSession startTestEvent(Arena arena) {
        EventScheduler.StartResult result = plugin.scheduler().startNow(TestGames.ID, arena.id(),
                new SessionOptions(false, 5, "test"));
        assertTrue(result.ok(), "event should start: " + result.errorKey());
        return result.session();
    }

    @Test
    void fullMatchRestoresPlayersExactlyAndClosesCleanly() {
        registerTestGame();
        Arena arena = createArena("flow", TestGames.ID, arenaWorld, 100, 65, 100, 8);
        PlayerMock alice = server.addPlayer("Alice");
        PlayerMock bob = server.addPlayer("Bob");
        alice.teleport(homeSpot(10.5, 70, -20.5));
        bob.teleport(homeSpot(-40.5, 64, 33.5));
        alice.getInventory().setItem(0, new ItemStack(Material.DIAMOND_SWORD));
        alice.getInventory().setItem(5, new ItemStack(Material.COBBLESTONE, 37));
        alice.getInventory().setHelmet(new ItemStack(Material.IRON_HELMET));
        alice.setLevel(17);
        alice.setExp(0.5f);
        alice.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 2400, 1));
        alice.setGameMode(GameMode.SURVIVAL);
        bob.getInventory().setItem(3, new ItemStack(Material.BREAD, 12));

        GameSession session = startTestEvent(arena);
        assertEquals(GameState.QUEUEING, session.state());
        assertEquals(GameSession.JoinOutcome.JOINED, session.join(alice));
        assertEquals(GameSession.JoinOutcome.ALREADY_QUEUED, session.join(alice));
        assertEquals(GameSession.JoinOutcome.JOINED, session.join(bob));

        waitForState(session, GameState.LOADING, 400);
        assertTrue(core.journal().has(alice.getUniqueId()), "snapshot must be journaled before arena state");
        waitForState(session, GameState.CINEMATIC, 200);
        assertEquals(GameMode.SPECTATOR, alice.getGameMode(), "first-time players watch the intro camera");
        waitForState(session, GameState.COUNTDOWN, 400);
        assertEquals("arcade", alice.getWorld().getName());
        assertTrue(alice.getInventory().isEmpty(), "minigame inventory starts empty");
        assertEquals(GameMode.ADVENTURE, alice.getGameMode());

        waitForState(session, GameState.RUNNING, 600);
        assertTrue(TestGames.SCRIPT.calls.contains("start"));
        waitForState(session, GameState.FINISHING, 200);
        assertEquals(2, session.finalRanking().size());
        waitUntil(() -> session.state() == GameState.CLOSED, 600);

        waitUntil(() -> "world".equals(alice.getWorld().getName()) && "world".equals(bob.getWorld().getName()), 100);
        assertEquals(10.5, alice.getLocation().getX(), 1.0E-6);
        assertEquals(-20.5, alice.getLocation().getZ(), 1.0E-6);
        assertEquals(Material.DIAMOND_SWORD, alice.getInventory().getItem(0).getType());
        assertEquals(37, alice.getInventory().getItem(5).getAmount());
        assertEquals(Material.IRON_HELMET, alice.getInventory().getHelmet().getType());
        assertEquals(17, alice.getLevel());
        assertEquals(0.5f, alice.getExp(), 1.0E-4);
        assertNotNull(alice.getPotionEffect(PotionEffectType.SPEED));
        assertEquals(GameMode.SURVIVAL, alice.getGameMode());
        assertEquals(12, bob.getInventory().getItem(3).getAmount());
        waitUntil(() -> !core.journal().has(alice.getUniqueId()) && !core.journal().has(bob.getUniqueId()), 200);
        assertTrue(TestGames.SCRIPT.calls.contains("cleanup"));
        assertFalse(core.arenas().isInUse(arena.id()), "arena lock released");
        assertEquals(0, session.entities().count(), "no display entities left behind");
        assertEquals(0, session.tasks().activeCount(), "no session tasks left behind");
        assertTrue(core.sessions().all().isEmpty());
        assertEquals(0, core.sessions().boundPlayers());
    }

    @Test
    void earthStateIsAppliedOnlyAfterArrivingHome() {
        registerTestGame();
        Arena arena = createArena("transit", TestGames.ID, arenaWorld, 100, 65, 100, 8);
        PlayerMock alice = server.addPlayer("Alice");
        PlayerMock bob = server.addPlayer("Bob");
        alice.teleport(homeSpot(12.5, 70, 12.5));
        bob.teleport(homeSpot(-12.5, 70, -12.5));
        alice.setGameMode(GameMode.SURVIVAL);
        alice.getInventory().setItem(0, new ItemStack(Material.DIAMOND_SWORD));
        List<String> atTeleport = new ArrayList<>();
        server.getPluginManager().registerEvents(new Listener() {
            @EventHandler
            public void onTeleport(PlayerTeleportEvent e) {
                if (e.getPlayer().equals(alice) && "arcade".equals(e.getFrom().getWorld().getName())
                        && "world".equals(e.getTo().getWorld().getName())) {
                    atTeleport.add(e.getPlayer().getGameMode() + ":" + e.getPlayer().getInventory().isEmpty());
                }
            }
        }, plugin);
        GameSession session = startTestEvent(arena);
        session.join(alice);
        session.join(bob);
        waitForState(session, GameState.RUNNING, 1200);
        alice.setFallDistance(40f);
        waitUntil(() -> session.state() == GameState.CLOSED, 1200);
        waitUntil(() -> "world".equals(alice.getWorld().getName()), 100);
        assertEquals(1, atTeleport.size(), "one teleport home");
        assertFalse(atTeleport.get(0).startsWith("SURVIVAL"), "own game mode must not apply before arriving: " + atTeleport);
        assertTrue(atTeleport.get(0).endsWith(":true"), "own items must not exist in the arena: " + atTeleport);
        assertEquals(GameMode.SURVIVAL, alice.getGameMode());
        assertEquals(Material.DIAMOND_SWORD, alice.getInventory().getItem(0).getType());
        assertEquals(0f, alice.getFallDistance(), 1.0E-6, "arena fall distance must not follow the player home");
        assertEquals(0, core.sessions().boundPlayers());
    }

    @Test
    void spectatorCamerasAreReleasedBeforeAPlayerGoesHome() {
        registerTestGame();
        TestGames.SCRIPT.eliminateAtTick = 100_000;
        Arena arena = createArena("camera", TestGames.ID, arenaWorld, 100, 65, 100, 8);
        PlayerMock alice = server.addPlayer("Alice");
        PlayerMock bob = server.addPlayer("Bob");
        PlayerMock carol = server.addPlayer("Carol");
        alice.teleport(homeSpot(40.5, 70, 40.5));
        bob.teleport(homeSpot(-40.5, 70, -40.5));
        carol.teleport(homeSpot(0.5, 70, 60.5));
        GameSession session = startTestEvent(arena);
        session.join(alice);
        session.join(bob);
        session.join(carol);
        waitForState(session, GameState.RUNNING, 1200);
        // Bob was knocked out and rides Alice's camera (vanilla spectator click)
        bob.setGameMode(GameMode.SPECTATOR);
        bob.setSpectatorTarget(alice);
        assertEquals(alice, bob.getSpectatorTarget());
        assertTrue(session.leave(alice));
        assertEquals(null, bob.getSpectatorTarget(), "Bob must not be carried to Alice's base");
        waitUntil(() -> "world".equals(alice.getWorld().getName()), 100);
        assertEquals("arcade", bob.getWorld().getName(), "Bob stays in the arena");
        session.stop(GameSession.StopReason.ADMIN);
        waitUntil(() -> session.state() == GameState.CLOSED, 600);
    }

    @Test
    void aCameraCannotBeStartedWhilePlayersAreBeingSentHome() {
        registerTestGame();
        TestGames.SCRIPT.eliminateAtTick = 100_000;
        Arena arena = createArena("camera2", TestGames.ID, arenaWorld, 100, 65, 100, 8);
        PlayerMock alice = server.addPlayer("Alice");
        PlayerMock bob = server.addPlayer("Bob");
        PlayerMock carol = server.addPlayer("Carol");
        alice.teleport(homeSpot(40.5, 70, 40.5));
        bob.teleport(homeSpot(-40.5, 70, -40.5));
        carol.teleport(homeSpot(0.5, 70, 60.5));
        GameSession session = startTestEvent(arena);
        session.join(alice);
        session.join(bob);
        session.join(carol);
        waitForState(session, GameState.RUNNING, 1200);
        var inPlay = new PlayerStartSpectatingEntityEvent(bob, bob, alice);
        server.getPluginManager().callEvent(inPlay);
        assertTrue(!inPlay.isCancelled(), "during the match a spectator may ride a camera");
        // the race seen on Paper: a spectator's click handled while the first player's teleport home is under way
        boolean[] sawIt = new boolean[2];
        server.getPluginManager().registerEvents(new Listener() {
            @EventHandler
            public void onTeleport(PlayerTeleportEvent event) {
                if (event.getPlayer() == alice && session.state() == GameState.RESTORING && !sawIt[0]) {
                    var late = new PlayerStartSpectatingEntityEvent(bob, bob, alice);
                    server.getPluginManager().callEvent(late);
                    sawIt[0] = true;
                    sawIt[1] = late.isCancelled();
                }
            }
        }, plugin);
        session.stop(GameSession.StopReason.ADMIN);
        waitUntil(() -> session.state() == GameState.CLOSED, 600);
        assertTrue(sawIt[0], "the test reached the moment it is about");
        assertTrue(sawIt[1], "Bob cannot start riding Alice's camera on her way home");
    }

    @Test
    void lateJoinSaysTheEventIsUnderWay() {
        registerTestGame();
        TestGames.SCRIPT.eliminateAtTick = 100_000;
        Arena arena = createArena("late", TestGames.ID, arenaWorld, 100, 65, 100, 8);
        PlayerMock alice = server.addPlayer("Alice");
        PlayerMock bob = server.addPlayer("Bob");
        PlayerMock carol = server.addPlayer("Carol");
        for (PlayerMock p : List.of(alice, bob, carol)) {
            p.teleport(homeSpot(p.getName().length() * 3 + 0.5, 70, 0.5));
        }
        GameSession session = startTestEvent(arena);
        session.join(alice);
        session.join(bob);
        waitForState(session, GameState.LOADING, 400);
        while (carol.nextComponentMessage() != null) {
            // drain the invitation
        }
        carol.performCommand("join");
        StringBuilder said = new StringBuilder();
        Component line;
        while ((line = carol.nextComponentMessage()) != null) {
            said.append(PlainTextComponentSerializer.plainText().serialize(line));
        }
        assertTrue(said.toString().contains("already under way"), said.toString());
        session.stop(GameSession.StopReason.ADMIN);
        waitUntil(() -> session.state() == GameState.CLOSED, 600);
    }

    @Test
    void soloTestSessionKeepsRunningUntilTheTesterLeaves() {
        registerTestGame();
        Arena arena = createArena("solo", TestGames.ID, arenaWorld, 100, 65, 100, 6);
        PlayerMock alice = server.addPlayer("Alice");
        alice.teleport(homeSpot(3.5, 70, 3.5));
        EventScheduler.StartResult result = plugin.scheduler().startNow(TestGames.ID, arena.id(),
                SessionOptions.test("Alice"));
        assertTrue(result.ok(), "test session should start: " + result.errorKey());
        GameSession session = result.session();
        session.join(alice);
        waitForState(session, GameState.RUNNING, 1200);
        // the test game tries to eliminate the only player at tick 40; a lone tester is never "last player standing"
        server.getScheduler().performTicks(200);
        assertTrue(session.state().isPlaying(), "solo test session must keep running, was " + session.state());
        assertTrue(session.isAlive(alice.getUniqueId()));
        assertTrue(session.leave(alice));
        waitUntil(() -> session.state() == GameState.CLOSED, 600);
        waitUntil(() -> "world".equals(alice.getWorld().getName()), 100);
        assertEquals(3.5, alice.getLocation().getX(), 1.0E-6);
    }

    @Test
    void notEnoughPlayersExtendsOnceThenCancelsWithoutTouchingPlayers() {
        registerTestGame();
        Arena arena = createArena("small", TestGames.ID, arenaWorld, 100, 65, 100, 6);
        PlayerMock alice = server.addPlayer("Alice");
        alice.teleport(homeSpot(1.5, 70, 1.5));
        alice.getInventory().setItem(0, new ItemStack(Material.APPLE, 3));
        GameSession session = startTestEvent(arena);
        session.join(alice);
        waitUntil(() -> session.state() == GameState.CLOSED, 2000);
        assertEquals("world", alice.getWorld().getName());
        assertEquals(3, alice.getInventory().getItem(0).getAmount());
        assertFalse(core.journal().has(alice.getUniqueId()));
        assertFalse(core.arenas().isInUse(arena.id()));
    }

    @Test
    void disconnectMidMatchRestoresStateAndRejoinReturnsHome() {
        registerTestGame();
        TestGames.SCRIPT.eliminateAtTick = 100_000;
        Arena arena = createArena("dc", TestGames.ID, arenaWorld, 100, 65, 100, 8);
        PlayerMock alice = server.addPlayer("Alice");
        PlayerMock bob = server.addPlayer("Bob");
        PlayerMock carol = server.addPlayer("Carol");
        alice.teleport(homeSpot(5.5, 70, 5.5));
        alice.getInventory().setItem(2, new ItemStack(Material.EMERALD, 9));
        GameSession session = startTestEvent(arena);
        session.join(alice);
        session.join(bob);
        session.join(carol);
        waitForState(session, GameState.RUNNING, 1200);
        alice.disconnect();
        assertFalse(session.isAlive(alice.getUniqueId()));
        assertEquals(9, alice.getInventory().getItem(2).getAmount(), "inventory restored on quit");
        assertTrue(core.journal().has(alice.getUniqueId()), "location still pending");
        alice.reconnect();
        waitUntil(() -> "world".equals(alice.getWorld().getName()), 200);
        assertEquals(5.5, alice.getLocation().getX(), 1.0E-6);
        waitUntil(() -> !core.journal().has(alice.getUniqueId()), 200);
        assertEquals(9, alice.getInventory().getItem(2).getAmount(), "no duplication after rejoin");
        assertEquals(GameState.RUNNING, session.state(), "match continues for remaining players");
        session.stop(GameSession.StopReason.ADMIN);
        waitUntil(() -> session.state() == GameState.CLOSED, 200);
    }

    @Test
    void pluginDisableMidMatchReturnsEveryoneSynchronously() {
        registerTestGame();
        TestGames.SCRIPT.eliminateAtTick = 100_000;
        Arena arena = createArena("shutdown", TestGames.ID, arenaWorld, 100, 65, 100, 8);
        PlayerMock alice = server.addPlayer("Alice");
        PlayerMock bob = server.addPlayer("Bob");
        alice.teleport(homeSpot(7.5, 71, 7.5));
        alice.getInventory().setItem(1, new ItemStack(Material.GOLD_INGOT, 4));
        GameSession session = startTestEvent(arena);
        session.join(alice);
        session.join(bob);
        waitForState(session, GameState.RUNNING, 1200);
        server.getPluginManager().disablePlugin(plugin);
        assertEquals("world", alice.getWorld().getName());
        assertEquals(7.5, alice.getLocation().getX(), 1.0E-6);
        assertEquals(4, alice.getInventory().getItem(1).getAmount());
        assertEquals(GameState.CLOSED, session.state());
    }

    @Test
    void arenaBlocksAreRestoredAfterTheMatch() {
        registerTestGame();
        TestGames.SCRIPT.protectRegion = true;
        TestGames.SCRIPT.changeBlock = true;
        Arena arena = createArena("blocks", TestGames.ID, arenaWorld, 100, 65, 100, 8);
        PlayerMock alice = server.addPlayer("Alice");
        PlayerMock bob = server.addPlayer("Bob");
        GameSession session = startTestEvent(arena);
        session.join(alice);
        session.join(bob);
        waitForState(session, GameState.RUNNING, 1200);
        server.getScheduler().performTicks(2);
        assertEquals(Material.AIR, arenaWorld.getBlockAt(100, 64, 100).getType());
        waitUntil(() -> session.state() == GameState.CLOSED, 1200);
        waitUntil(() -> !core.arenas().isInUse(arena.id()), 100);
        assertEquals(Material.STONE, arenaWorld.getBlockAt(100, 64, 100).getType());
    }
}
