package com.cuffcl.arcade.game.hexfall;

import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.scheduler.EventScheduler;
import com.cuffcl.arcade.session.GameSession;
import com.cuffcl.arcade.session.SessionOptions;
import com.cuffcl.arcade.state.GameState;
import com.cuffcl.arcade.support.ArcadeTestBase;
import com.cuffcl.arcade.support.GameArenas;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerMoveEvent;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Real playtest exploit: holding W and spamming SPACE, players crossed tiles that never fell.
 * A jump-spamming player touches the floor for exactly one client tick, and the client's ticks are
 * not aligned with the server's: on a real connection the landing packet and the next jump packet
 * often arrive in the same server tick. Hexfall only looked at each player once per tick, saw them
 * already back in the air, and never cracked the tile (seen on Paper: 2 of 31 tiles at 100 ms ping,
 * 7 of 31 at 200 ms). Every movement packet that rests the feet on a tile must crack it.
 */
class HexfallSpamJumpTest extends ArcadeTestBase {

    private static final int TOP = 79; // GameArenas: the top layer is at cy - 1, feet stand at 80

    private GameSession running(List<PlayerMock> players) {
        Arena arena = GameArenas.build("hexfall", arenaWorld, 200, 80, 200);
        core.arenas().put(arena);
        EventScheduler.StartResult result = plugin.scheduler().startNow("hexfall", arena.id(),
                new SessionOptions(false, 3, "test"));
        assertTrue(result.ok(), result.errorKey());
        for (PlayerMock p : players) {
            assertEquals(GameSession.JoinOutcome.JOINED, result.session().join(p));
        }
        GameSession session = result.session();
        waitForState(session, GameState.RUNNING, 1500);
        server.getScheduler().performTicks(45); // past the 40-tick start grace
        return session;
    }

    private List<PlayerMock> players(int n, String prefix) {
        List<PlayerMock> players = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            PlayerMock p = server.addPlayer(prefix + i);
            p.teleport(homeSpot(5.5 + i, 64, 5.5));
            players.add(p);
        }
        return players;
    }

    /** One movement packet: the event every listener sees, then the player is where the packet says. */
    private void move(PlayerMock player, Location to) {
        PlayerMoveEvent event = new PlayerMoveEvent(player, player.getLocation(), to);
        server.getPluginManager().callEvent(event);
        if (!event.isCancelled()) {
            player.setLocation(event.getTo());
        }
    }

    /** A free tile: still the floor's own block, nobody standing on it. */
    private int[] freeTile(int dx) {
        for (int x = 192 + dx; x <= 208; x++) {
            for (int z = 192; z <= 208; z++) {
                Material m = arenaWorld.getBlockAt(x, TOP, z).getType();
                boolean occupied = false;
                for (Player p : server.getOnlinePlayers()) {
                    Location l = p.getLocation();
                    occupied |= Math.abs(l.getX() - (x + 0.5)) < 2 && Math.abs(l.getZ() - (z + 0.5)) < 2;
                }
                if (!occupied && m != Material.AIR && m != Material.RED_TERRACOTTA && m != Material.RED_STAINED_GLASS) {
                    return new int[] {x, z};
                }
            }
        }
        throw new IllegalStateException("no free tile");
    }

    @Test
    void aLandingSeenOnlyBetweenTwoTicksStillCracksTheTile() {
        List<PlayerMock> players = players(2, "Spam");
        GameSession session = running(players);
        PlayerMock spammer = players.get(0);
        int[] tile = freeTile(0);
        Material floor = arenaWorld.getBlockAt(tile[0], TOP, tile[1]).getType();
        double x = tile[0] + 0.5;
        double z = tile[1] + 0.5;
        spammer.teleport(new Location(arenaWorld, x, TOP + 2.2, z));
        server.getScheduler().performTicks(1);

        // one server tick receives both packets: the landing, then the jump that follows it at once
        move(spammer, new Location(arenaWorld, x, TOP + 1.0, z));
        move(spammer, new Location(arenaWorld, x, TOP + 1.42, z));
        server.getScheduler().performTicks(1);

        assertNotEquals(floor, arenaWorld.getBlockAt(tile[0], TOP, tile[1]).getType(),
                "the tile the player landed on has cracked although every tick saw them in the air");
        server.getScheduler().performTicks(20);
        assertEquals(Material.AIR, arenaWorld.getBlockAt(tile[0], TOP, tile[1]).getType(), "and it drops");
        session.stop(GameSession.StopReason.ADMIN);
        waitUntil(() -> session.state() == GameState.CLOSED, 600);
    }

    @Test
    void aNormalJumpCracksTheTileUnderItOnlyADoubleJumpCarriesOver() {
        List<PlayerMock> players = players(2, "Air");
        GameSession session = running(players);
        PlayerMock jumper = players.get(0);
        int[] tile = freeTile(0);
        Material floor = arenaWorld.getBlockAt(tile[0], TOP, tile[1]).getType();
        double x = tile[0] + 0.5;
        double z = tile[1] + 0.5;
        // high above (a double jump): the tile under the path is not cracked
        for (double y : new double[] {TOP + 4.0, TOP + 3.0, TOP + 2.4}) {
            move(jumper, new Location(arenaWorld, x, y, z));
        }
        server.getScheduler().performTicks(1);
        assertEquals(floor, arenaWorld.getBlockAt(tile[0], TOP, tile[1]).getType(), "a double jump carries over tiles");
        // within a normal jump's height (1.25 blocks): cracked, exactly as if walked on. Holding W and
        // hammering SPACE cracks every tile under the path (the playtest exploit)
        move(jumper, new Location(arenaWorld, x, TOP + 2.0, z));
        server.getScheduler().performTicks(1);
        assertEquals(Material.RED_TERRACOTTA, arenaWorld.getBlockAt(tile[0], TOP, tile[1]).getType(),
                "a tile under a normal jump cracks");
        session.stop(GameSession.StopReason.ADMIN);
        waitUntil(() -> session.state() == GameState.CLOSED, 600);
    }
}
