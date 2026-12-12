package com.cuffcl.arcade.game.pulsetiles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.game.games.pulsetiles.PushAbility;
import com.cuffcl.arcade.scheduler.EventScheduler;
import com.cuffcl.arcade.session.GameSession;
import com.cuffcl.arcade.session.SessionOptions;
import com.cuffcl.arcade.state.GameState;
import com.cuffcl.arcade.support.ArcadeTestBase;
import com.cuffcl.arcade.support.GameArenas;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

/** The Pulse Tiles PUSH: knockback only, 30 second cooldown, never kept or dropped. */
class PulsePushTest extends ArcadeTestBase {

    private static final int SLOT = 4;

    @SuppressWarnings("removal")
    private static EntityDamageByEntityEvent hit(Player attacker, Player victim) {
        DamageSource source = DamageSource.builder(DamageType.PLAYER_ATTACK).withCausingEntity(attacker)
                .withDirectEntity(attacker).build();
        return new EntityDamageByEntityEvent(attacker, victim, EntityDamageEvent.DamageCause.ENTITY_ATTACK, source, 1.0);
    }

    @Test
    void cooldownCountsDownAndBlocksSpam() {
        PushAbility push = new PushAbility(600);
        UUID id = UUID.randomUUID();
        assertTrue(push.ready(id, 0));
        assertTrue(push.use(id, 100));
        assertFalse(push.use(id, 101), "no spam");
        assertEquals(30, push.secondsLeft(id, 100));
        assertEquals(29, push.secondsLeft(id, 120));
        assertEquals(1, push.secondsLeft(id, 699));
        assertFalse(push.ready(id, 699));
        assertTrue(push.ready(id, 700));
        assertEquals(0, push.secondsLeft(id, 700));
        assertTrue(push.use(id, 700));
    }

    @Test
    void aPushNeverUsedIsReadyAtAnyTime() {
        PushAbility push = new PushAbility(600);
        UUID id = UUID.randomUUID();
        for (long now : new long[] {0, 1, 100, 20_000, Long.MAX_VALUE / 2}) {
            assertEquals(0, push.secondsLeft(id, now), "never used, tick " + now);
            assertTrue(push.ready(id, now));
        }
    }

    @Test
    void knockbackPointsAwayFromThePusherWithBoundedStrength() {
        double[] v = PushAbility.knockback(0, 0, 3, 4, 0.95, 0.38, 0, 1);
        assertEquals(0.95 * 0.6, v[0], 1.0E-9);
        assertEquals(0.38, v[1], 1.0E-9);
        assertEquals(0.95 * 0.8, v[2], 1.0E-9);
        double[] same = PushAbility.knockback(5, 5, 5, 5, 0.95, 0.38, 0, -1);
        assertEquals(-0.95, same[2], 1.0E-9, "standing on each other: pushed the way the pusher faces");
    }

    @Test
    void pushIsKnockbackOnlyCoolsDownAndLeavesNothingBehind() {
        Arena arena = GameArenas.build("pulse_tiles", arenaWorld, 300, 64, 300);
        core.arenas().put(arena);
        List<PlayerMock> players = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            PlayerMock p = server.addPlayer("Pusher" + i);
            p.teleport(homeSpot(20.5 + i, 64, 20.5));
            p.getInventory().setItem(SLOT, new ItemStack(Material.EMERALD, 7));
            players.add(p);
        }
        EventScheduler.StartResult result = plugin.scheduler().startNow("pulse_tiles", arena.id(),
                new SessionOptions(false, 3, "test"));
        assertTrue(result.ok(), result.errorKey());
        GameSession session = result.session();
        for (PlayerMock p : players) {
            session.join(p);
        }
        waitForState(session, GameState.RUNNING, 1500);
        server.getScheduler().performTicks(2);
        PlayerMock a = players.get(0);
        PlayerMock b = players.get(1);
        for (PlayerMock p : players) {
            ItemStack item = p.getInventory().getItem(SLOT);
            assertTrue(item != null && item.getType() == Material.BREEZE_ROD, "every participant gets the push item");
        }

        PlayerDropItemEvent drop = new PlayerDropItemEvent(a, (Item) arenaWorld.dropItem(a.getLocation(),
                a.getInventory().getItem(SLOT)));
        server.getPluginManager().callEvent(drop);
        assertTrue(drop.isCancelled(), "the push item cannot be dropped");

        a.getInventory().setHeldItemSlot(SLOT);
        b.teleport(a.getLocation().add(1.5, 0, 0));
        double health = b.getHealth();
        b.setVelocity(new Vector());
        EntityDamageByEntityEvent first = hit(a, b);
        server.getPluginManager().callEvent(first);
        assertTrue(first.isCancelled(), "no normal damage");
        assertEquals(health, b.getHealth(), 1.0E-9);
        assertTrue(b.getVelocity().getX() > 0.5, "knocked away from the pusher: " + b.getVelocity());

        b.setVelocity(new Vector());
        server.getPluginManager().callEvent(hit(a, b));
        assertEquals(0, b.getVelocity().length(), 1.0E-9, "second push within 30 s does nothing");

        // an eliminated player (spectator) cannot push and loses the item
        PlayerMock c = players.get(2);
        session.game().onFallOut(c);
        waitUntil(() -> !session.isAlive(c.getUniqueId()), 100);
        server.getScheduler().performTicks(2);
        ItemStack left = c.getInventory().getItem(SLOT);
        assertTrue(left == null || left.getType() != Material.BREEZE_ROD, "spectators have no push item");
        b.setVelocity(new Vector());
        c.teleport(b.getLocation().add(-1, 0, 0));
        server.getPluginManager().callEvent(hit(c, b));
        assertEquals(0, b.getVelocity().length(), 1.0E-9, "spectators cannot push");

        session.stop(GameSession.StopReason.ADMIN);
        waitUntil(() -> session.state() == GameState.CLOSED, 600);
        waitUntil(() -> players.stream().allMatch(p -> "world".equals(p.getWorld().getName())), 300);
        for (PlayerMock p : players) {
            ItemStack back = p.getInventory().getItem(SLOT);
            assertTrue(back != null && back.getType() == Material.EMERALD && back.getAmount() == 7,
                    "own inventory restored exactly for " + p.getName());
            for (ItemStack any : p.getInventory().getContents()) {
                assertTrue(any == null || any.getType() != Material.BREEZE_ROD, "push item gone after the match");
            }
        }
        assertNull(core.sessions().sessionOf(a));
    }
}
