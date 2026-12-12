package com.cuffcl.arcade.game.hotpotato;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.game.games.hotpotato.HotPotatoGame;
import com.cuffcl.arcade.scheduler.EventScheduler;
import com.cuffcl.arcade.session.GameSession;
import com.cuffcl.arcade.session.SessionOptions;
import com.cuffcl.arcade.state.GameState;
import com.cuffcl.arcade.support.ArcadeTestBase;
import com.cuffcl.arcade.support.GameArenas;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

/** The potato is handed out at GO, while passing waits until everyone has landed from the launch. */
class HotPotatoStartTest extends ArcadeTestBase {

    private static boolean holds(PlayerMock p) {
        return p.getInventory().getItem(0) != null && p.getInventory().getItem(0).getType() == Material.BAKED_POTATO;
    }

    /** Simulates a melee hit the way the server reports it (tests may construct server events). */
    @SuppressWarnings("removal")
    private static EntityDamageByEntityEvent hit(Player attacker, Player victim) {
        DamageSource source = DamageSource.builder(DamageType.PLAYER_ATTACK).withCausingEntity(attacker)
                .withDirectEntity(attacker).build();
        return new EntityDamageByEntityEvent(attacker, victim, EntityDamageEvent.DamageCause.ENTITY_ATTACK, source, 1.0);
    }

    @Test
    void holderIsChosenAtGoAndCannotPassMidLaunch() {
        Arena arena = GameArenas.build("hot_potato", arenaWorld, 0, 64, 0);
        core.arenas().put(arena);
        List<PlayerMock> players = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            PlayerMock p = server.addPlayer("H" + i);
            p.teleport(homeSpot(5.5 + i, 70, 5.5));
            players.add(p);
        }
        EventScheduler.StartResult result = plugin.scheduler().startNow("hot_potato", arena.id(),
                new SessionOptions(false, 3, "test"));
        assertTrue(result.ok(), result.errorKey());
        GameSession session = result.session();
        players.forEach(session::join);
        waitForState(session, GameState.RUNNING, 2400);
        server.getScheduler().performTicks(1);
        List<PlayerMock> holders = players.stream().filter(HotPotatoStartTest::holds).toList();
        assertEquals(1, holders.size(), "exactly one holder right at GO");
        PlayerMock holder = holders.get(0);
        PlayerMock other = players.stream().filter(p -> p != holder).findFirst().orElseThrow();

        EntityDamageByEntityEvent midAir = hit(holder, other);
        server.getPluginManager().callEvent(midAir);
        assertTrue(holds(holder), "no pass while players are still flying from the launch");

        server.getScheduler().performTicks(HotPotatoGame.LAUNCH_TICKS + 1);
        EntityDamageByEntityEvent landed = hit(holder, other);
        server.getPluginManager().callEvent(landed);
        assertTrue(holds(other), "after landing the hit passes the potato");
        assertTrue(!holds(holder));
        assertTrue(landed.isCancelled() || landed.getDamage() == 0, "passing never deals damage");
    }
}
