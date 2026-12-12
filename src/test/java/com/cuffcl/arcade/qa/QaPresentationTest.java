package com.cuffcl.arcade.qa;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.config.ArcadeSettings;
import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.game.QaRequest;
import com.cuffcl.arcade.session.GameSession;
import com.cuffcl.arcade.session.SessionOptions;
import com.cuffcl.arcade.state.GameState;
import com.cuffcl.arcade.support.ArcadeTestBase;
import com.cuffcl.arcade.support.GameArenas;
import java.util.List;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.GameMode;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

/** Presentation details the visual QA pass relies on. */
class QaPresentationTest extends ArcadeTestBase {

    private static String said(PlayerMock p) {
        StringBuilder out = new StringBuilder();
        Component line;
        while ((line = p.nextComponentMessage()) != null) {
            out.append(PlainTextComponentSerializer.plainText().serialize(line)).append('\n');
        }
        return out.toString();
    }

    private PlayerMock player(String name, double x) {
        PlayerMock p = server.addPlayer(name);
        p.setOp(true);
        p.teleport(homeSpot(x, 70, 0.5));
        p.setGameMode(GameMode.SURVIVAL);
        return p;
    }

    @Test
    void simonQaShowsDebugToTheQaAdminButNeverInRealMatches() {
        Arena arena = GameArenas.build("simon_says", arenaWorld, 0, 64, 0);
        core.arenas().put(arena);
        PlayerMock admin = player("Admin", 20.5);
        assertTrue(plugin.qa().begin(admin, QaRequest.Kind.SIMON, List.of("simon_says"), "basic", null, false));
        GameSession qaSession = core.sessions().sessionOf(admin);
        waitUntil(() -> qaSession.state() == GameState.CLOSED, 4000);
        String qaChat = said(admin);
        assertTrue(qaChat.contains("[QA] Challenge #1"), "QA admin sees the challenge debug: " + qaChat);
        assertTrue(qaChat.contains("Expected: ") && qaChat.contains("Deadline: "), qaChat);
        assertFalse(qaChat.contains("Challenge #4"), "the basic script issues three commands");

        PlayerMock a = player("A", 1.5);
        PlayerMock b = player("B", 3.5);
        GameSession real = plugin.scheduler().startNow("simon_says", arena.id(), new SessionOptions(false, 2, "test")).session();
        real.join(a);
        real.join(b);
        waitUntil(() -> real.state() == GameState.RUNNING, 2000);
        server.getScheduler().performTicks(400);
        String realChat = said(a) + said(b);
        assertFalse(realChat.contains("Challenge #") || realChat.contains("[QA]"), "no debug in real matches: " + realChat);
        real.stop(GameSession.StopReason.ADMIN);
        waitUntil(() -> real.state() == GameState.CLOSED, 600);
    }

    @Test
    void stoppingDuringAnIntroReleasesTheCameraAndTheFreeze() {
        Arena arena = GameArenas.build("core_collapse", arenaWorld, 0, 64, 0);
        core.arenas().put(arena);
        PlayerMock a = player("A", 1.5);
        PlayerMock b = player("B", 4.5);
        a.setAllowFlight(true);
        GameSession session = plugin.scheduler().startNow("core_collapse", arena.id(), new SessionOptions(false, 2, "test")).session();
        session.join(a);
        session.join(b);
        waitUntil(() -> session.state() == GameState.CINEMATIC, 2000);
        server.getScheduler().performTicks(10);
        assertEquals(GameMode.SPECTATOR, a.getGameMode(), "watching the intro camera");
        session.stop(GameSession.StopReason.ADMIN);
        waitUntil(() -> session.state() == GameState.CLOSED, 600);
        waitUntil(() -> "world".equals(a.getWorld().getName()), 100);
        for (PlayerMock p : List.of(a, b)) {
            assertNull(p.getSpectatorTarget(), p.getName() + " still attached to the camera");
            assertEquals(GameMode.SURVIVAL, p.getGameMode());
            assertFalse(p.isInvisible());
        }
        assertTrue(a.getAllowFlight(), "flight permission restored");
        assertTrue(plugin.qa().taggedEntities().isEmpty(), "camera entity removed");
    }

    @Test
    void disconnectingDuringAnIntroRestoresOnRejoin() {
        Arena arena = GameArenas.build("core_collapse", arenaWorld, 0, 64, 0);
        core.arenas().put(arena);
        PlayerMock a = player("A", 1.5);
        PlayerMock b = player("B", 4.5);
        GameSession session = plugin.scheduler().startNow("core_collapse", arena.id(), new SessionOptions(false, 2, "test")).session();
        session.join(a);
        session.join(b);
        waitUntil(() -> session.state() == GameState.CINEMATIC, 2000);
        a.disconnect();
        server.getScheduler().performTicks(5);
        assertEquals(GameMode.SURVIVAL, a.getGameMode(), "state restored immediately on quit");
        assertNull(a.getSpectatorTarget());
        a.reconnect();
        waitUntil(() -> "world".equals(a.getWorld().getName()), 200);
        assertEquals(1.5, a.getLocation().getX(), 1.0E-6);
        session.stop(GameSession.StopReason.ADMIN);
        waitUntil(() -> session.state() == GameState.CLOSED, 600);
    }

    @Test
    void symbolsAreConfigurableAndHaveATextFallback() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("symbols.trophy", "🏆");
        yaml.set("symbols-text.trophy", "[WIN]");
        yaml.set("t", "<sym:trophy> VICTORY <sym:trophy>");
        ArcadeSettings.Branding branding = new ArcadeSettings.Branding("ARCADE", "EVENT", "");
        Messages emoji = new Messages(yaml, null, branding, Logger.getLogger("test"));
        assertEquals("🏆 VICTORY 🏆", PlainTextComponentSerializer.plainText().serialize(emoji.get("t")));
        yaml.set("symbol-style", "text");
        Messages text = new Messages(yaml, null, branding, Logger.getLogger("test"));
        assertEquals("[WIN] VICTORY [WIN]", PlainTextComponentSerializer.plainText().serialize(text.get("t")));
    }

    @Test
    void bundledMessagesUseConfigurableSymbolsAndEveryEliminationHasASubtitle() {
        Messages m = core.messages();
        assertEquals("[WIN]", m.raw("symbols-text.trophy"));
        assertTrue(m.raw("results.header").contains("<sym:trophy>") || m.has("symbols.trophy"));
        for (var e : QaService.CAUSES.entrySet()) {
            if (e.getKey().equals("beacon_blitz")) {
                continue; // nobody is eliminated in Beacon Blitz
            }
            assertTrue(m.has("games." + e.getKey() + ".out." + e.getValue()), e.getKey() + " has no elimination subtitle");
        }
        String eye = PlainTextComponentSerializer.plainText().serialize(m.get("games.void_gaze.out.gazed"));
        assertEquals("THE EYE SAW YOU", eye);
    }
}
