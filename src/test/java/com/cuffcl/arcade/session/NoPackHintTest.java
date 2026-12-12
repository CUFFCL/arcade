package com.cuffcl.arcade.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.support.ArcadeTestBase;
import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.fx.PackStatus;
import com.cuffcl.arcade.scheduler.EventScheduler;
import com.cuffcl.arcade.support.GameArenas;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

/**
 * Real playtest: a player who declined the pack heard no Simon and nothing told them why. Joining
 * a match without the pack now says what they miss and how to get it; players with the pack (or
 * whose status the server never saw) are not bothered.
 */
class NoPackHintTest extends ArcadeTestBase {

    @AfterEach
    void forgetPacks() {
        PackStatus.clear();
    }

    private List<String> chat(PlayerMock player) {
        List<String> out = new ArrayList<>();
        Component c;
        while ((c = player.nextComponentMessage()) != null) {
            out.add(PlainTextComponentSerializer.plainText().serialize(c));
        }
        return out;
    }

    private boolean hinted(PlayerMock player) {
        return chat(player).stream().anyMatch(line -> line.contains("without the arcade's resource pack"));
    }

    @Test
    void onlyPlayersWithoutThePackAreToldHowToGetIt() {
        Arena arena = GameArenas.build("hot_potato", arenaWorld, 200, 80, 200);
        core.arenas().put(arena);
        EventScheduler.StartResult result = plugin.scheduler().startNow("hot_potato", arena.id(),
                new SessionOptions(false, 3, "test"));
        assertTrue(result.ok(), result.errorKey());

        PlayerMock declined = server.addPlayer("Declined");
        PlayerMock loaded = server.addPlayer("Loaded");
        PlayerMock unknown = server.addPlayer("Unknown");
        PackStatus.report(declined.getUniqueId(), PlayerResourcePackStatusEvent.Status.DECLINED);
        PackStatus.report(loaded.getUniqueId(), PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED);
        for (PlayerMock p : List.of(declined, loaded, unknown)) {
            chat(p);
            assertEquals(GameSession.JoinOutcome.JOINED, result.session().join(p));
        }

        assertTrue(hinted(declined));
        assertFalse(hinted(loaded));
        assertFalse(hinted(unknown));
    }
}
