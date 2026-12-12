package com.cuffcl.arcade.game.games.hotpotato;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.scheduler.EventScheduler;
import com.cuffcl.arcade.session.GameSession;
import com.cuffcl.arcade.session.SessionOptions;
import com.cuffcl.arcade.state.GameState;
import com.cuffcl.arcade.support.ArcadeTestBase;
import com.cuffcl.arcade.support.GameArenas;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.NamespacedKey;
import org.bukkit.event.player.PlayerRecipeDiscoverEvent;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

/** What a real client showed: bodies filling the screen on the start block, and recipe toasts mid-match. */
class HotPotatoStackTest extends ArcadeTestBase {

    private final List<PlayerMock> players = new ArrayList<>();

    private GameSession match(int count) {
        Arena arena = GameArenas.build("hot_potato", arenaWorld, 300, 64, 300);
        core.arenas().put(arena);
        EventScheduler.StartResult result = plugin.scheduler().startNow("hot_potato", arena.id(), new SessionOptions(false, 3, "test"));
        assertTrue(result.ok(), result.errorKey());
        for (int i = 0; i < count; i++) {
            PlayerMock p = server.addPlayer("Spud" + i);
            p.teleport(homeSpot(20.5 + i, 64, 20.5));
            players.add(p);
            result.session().join(p);
        }
        return result.session();
    }

    private boolean anyoneSeesAnyone() {
        for (PlayerMock a : players) {
            for (PlayerMock b : players) {
                if (a != b && a.isOnline() && b.isOnline() && a.canSee(b)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean everyoneSeesEveryone() {
        for (PlayerMock a : players) {
            for (PlayerMock b : players) {
                if (a != b && a.isOnline() && b.isOnline() && !a.canSee(b)) {
                    return false;
                }
            }
        }
        return true;
    }

    @Test
    void onTheStartBlockNobodySeesTheOthersAndAtGoEveryoneDoes() {
        GameSession session = match(4);
        waitForState(session, GameState.COUNTDOWN, 1500);
        assertFalse(anyoneSeesAnyone(), "stacked on one block: hidden from each other");
        waitForState(session, GameState.RUNNING, 400);
        server.getScheduler().performTicks(1);
        assertTrue(everyoneSeesEveryone(), "launched: everyone visible again");
        session.stop(GameSession.StopReason.ADMIN);
        waitUntil(() -> session.state() == GameState.CLOSED, 800);
        assertTrue(everyoneSeesEveryone());
    }

    @Test
    void stoppedOrLeftBeforeGoEveryoneIsVisibleAgain() {
        GameSession session = match(4);
        waitForState(session, GameState.COUNTDOWN, 1500);
        PlayerMock leaver = players.get(0);
        session.leave(leaver);
        for (PlayerMock other : players.subList(1, 4)) {
            assertTrue(leaver.canSee(other) && other.canSee(leaver), "whoever leaves sees and is seen");
        }
        session.stop(GameSession.StopReason.ADMIN);
        waitUntil(() -> session.state() == GameState.CLOSED, 800);
        assertTrue(everyoneSeesEveryone(), "nobody stays hidden on the main world");
        assertFalse(((HotPotatoGame) session.game()).stackHidden());
    }

    @Test
    void aMatchUnlocksNoRecipesButTheServerStillDoes() {
        GameSession session = match(3);
        waitForState(session, GameState.RUNNING, 1500);
        PlayerRecipeDiscoverEvent inMatch = new PlayerRecipeDiscoverEvent(players.get(0), NamespacedKey.minecraft("baked_potato"), true);
        server.getPluginManager().callEvent(inMatch);
        assertTrue(inMatch.isCancelled(), "no toast, no recipe from a match");
        PlayerMock outside = server.addPlayer("Farmer");
        PlayerRecipeDiscoverEvent elsewhere = new PlayerRecipeDiscoverEvent(outside, NamespacedKey.minecraft("baked_potato"), true);
        server.getPluginManager().callEvent(elsewhere);
        assertFalse(elsewhere.isCancelled(), "the rest of the server is untouched");
        session.stop(GameSession.StopReason.ADMIN);
        waitUntil(() -> session.state() == GameState.CLOSED, 800);
    }
}
