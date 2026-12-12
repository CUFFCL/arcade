package com.cuffcl.arcade.cinematic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.scheduler.EventScheduler;
import com.cuffcl.arcade.session.GameSession;
import com.cuffcl.arcade.session.SessionOptions;
import com.cuffcl.arcade.state.GameState;
import com.cuffcl.arcade.support.ArcadeTestBase;
import com.cuffcl.arcade.support.GameArenas;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Mannequin;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

/**
 * Playtest request: the example players in an intro are the match's own players, picked at random
 * (luck decides who stars), never the same player twice in one intro. When the intro needs more
 * example players than the match has, the rest keep the plain look.
 */
class IntroCastTest extends ArcadeTestBase {

    /** The label of every example player the intro of {@code game} spawned, recorded tick by tick. */
    private List<String> cast(String game, int playerCount) {
        Arena arena = GameArenas.build(game, arenaWorld, 0, 64, 0);
        core.arenas().put(arena);
        List<PlayerMock> players = new ArrayList<>();
        for (int i = 0; i < playerCount; i++) {
            PlayerMock p = server.addPlayer("Cast" + playerCount + "x" + i);
            p.teleport(homeSpot(3.5 + i, 64, 3.5));
            players.add(p);
        }
        EventScheduler.StartResult result = plugin.scheduler().startNow(game, arena.id(),
                new SessionOptions(false, 3, "test"));
        assertTrue(result.ok(), result.errorKey());
        GameSession session = result.session();
        players.forEach(session::join);
        waitForState(session, GameState.CINEMATIC, 1500);
        Map<UUID, String> seen = new LinkedHashMap<>();
        for (int t = 0; t < 400 && session.state() == GameState.CINEMATIC; t++) {
            for (Mannequin m : arenaWorld.getEntitiesByClass(Mannequin.class)) {
                seen.putIfAbsent(m.getUniqueId(), PlainTextComponentSerializer.plainText().serialize(m.getDescription()));
            }
            server.getScheduler().performTicks(1);
        }
        session.stop(GameSession.StopReason.ADMIN);
        waitUntil(() -> session.state() == GameState.CLOSED, 600);
        List<String> labels = new ArrayList<>(seen.values());
        Collections.sort(labels);
        return labels;
    }

    @Test
    void everyExamplePlayerIsADifferentPlayerOfTheMatch() {
        // Hot Potato's intro has three example players
        List<String> labels = cast("hot_potato", 3);
        assertEquals(List.of("Cast3x0", "Cast3x1", "Cast3x2"), labels, "three players, three different parts");
    }

    @Test
    void moreExamplePlayersThanPlayersKeepThePlainLook() {
        // Pulse Tiles' intro has three example players and the game starts with two
        List<String> labels = cast("pulse_tiles", 2);
        assertEquals(3, labels.size(), labels.toString());
        assertEquals(Set.of("Cast2x0", "Cast2x1"), labels.stream().filter(l -> l.startsWith("Cast")).collect(Collectors.toSet()),
                "each player exactly once: " + labels);
        assertEquals(1, labels.stream().filter("Player"::equals).count(), "the third keeps the plain look: " + labels);
    }
}
