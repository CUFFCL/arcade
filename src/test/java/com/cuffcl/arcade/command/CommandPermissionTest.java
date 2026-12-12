package com.cuffcl.arcade.command;

import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.arena.ArenaManager;
import com.cuffcl.arcade.arena.ArenaSize;
import com.cuffcl.arcade.support.ArcadeTestBase;
import com.cuffcl.arcade.support.TestGames;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Who may run what, and what the arena commands really change. */
class CommandPermissionTest extends ArcadeTestBase {

    private PlayerMock player() {
        PlayerMock p = server.addPlayer("Plain");
        p.setOp(false);
        return p;
    }

    private String lastMessage(PlayerMock p) {
        String last = "";
        Component c;
        while ((c = p.nextComponentMessage()) != null) {
            last = PlainTextComponentSerializer.plainText().serialize(c);
        }
        return last;
    }

    @ParameterizedTest(name = "/minigame {0}")
    @ValueSource(strings = {"start hot_potato", "schedule hot_potato", "next 30", "stop", "overtime", "kick Someone", "debug", "reload",
            "version", "setup", "qa", "arena list", "arena info x", "arena validate x", "arena preview hot_potato 4", "arena size x small",
            "arena capacity x 2 6", "arena recommended x 4", "arena weight x 2", "arena name x Y", "arena tag x add y", "arena enable x",
            "arena disable x", "arena test x", "arena select hot_potato x"})
    void aPlayerWithoutStaffRightsIsRefusedEveryStaffCommand(String command) {
        PlayerMock p = player();
        p.performCommand("minigame " + command);
        assertTrue(lastMessage(p).toLowerCase().contains("permission"), "/minigame " + command + " must refuse");
        assertEquals(0, core.sessions().all().size(), "and do nothing");
    }

    @Test
    void staffCommandsAreNotOfferedInTabCompletion() {
        PlayerMock p = player();
        var command = plugin.getCommand("minigame");
        List<String> offered = command.getTabCompleter().onTabComplete(p, command, "minigame", new String[] {""});
        assertTrue(offered.contains("join"));
        for (String staff : List.of("start", "stop", "setup", "qa", "arena", "debug", "reload", "kick", "version")) {
            assertFalse(offered.contains(staff), staff + " is hidden");
        }
        assertEquals(List.of(), command.getTabCompleter().onTabComplete(p, command, "minigame", new String[] {"arena", ""}));
    }

    @Test
    void eachArenaActionNeedsItsOwnPermission() {
        registerTestGame();
        createArena("perm", TestGames.ID, arenaWorld, 100, 65, 100, 8);
        PlayerMock start = server.addPlayer("Starter");
        start.setOp(false);
        start.addAttachment(plugin, Permissions.START, true);
        start.performCommand("minigame arena select " + TestGames.ID + " perm");
        assertEquals("perm", core.arenas().forcedNext(TestGames.ID), "start may choose the next arena");
        start.performCommand("minigame arena size perm large");
        assertEquals(ArenaSize.ANY, core.arenas().get("perm").orElseThrow().profile().size(), "but not change it");

        PlayerMock admin = server.addPlayer("Admin");
        admin.setOp(false);
        admin.addAttachment(plugin, Permissions.ADMIN, true);
        admin.performCommand("minigame arena list");
        assertFalse(lastMessage(admin).toLowerCase().contains("permission"), "admin may look");
        admin.performCommand("minigame arena disable perm");
        assertTrue(core.arenas().get("perm").orElseThrow().enabled(), "but not change");

        PlayerMock setup = server.addPlayer("Setter");
        setup.setOp(false);
        setup.addAttachment(plugin, Permissions.SETUP, true);
        setup.performCommand("minigame arena size perm large");
        assertEquals(ArenaSize.LARGE, core.arenas().get("perm").orElseThrow().profile().size());
    }

    @Test
    void theArenaCommandsChangeWhatTheySay() {
        registerTestGame();
        createArena("cmd", TestGames.ID, arenaWorld, 100, 65, 100, 8);
        PlayerMock op = server.addPlayer("Op");
        op.setOp(true);
        op.performCommand("minigame arena size cmd medium");
        Arena a = core.arenas().get("cmd").orElseThrow();
        assertEquals(ArenaSize.MEDIUM, a.profile().size());
        assertEquals(new ArenaManager.Capacity(7, 14), core.arenas().capacityOf(a), "the range of its size");
        op.performCommand("minigame arena capacity cmd 3 9");
        assertEquals(new ArenaManager.Capacity(3, 9), core.arenas().capacityOf(core.arenas().get("cmd").orElseThrow()));
        op.performCommand("minigame arena capacity cmd default");
        assertEquals(new ArenaManager.Capacity(7, 14), core.arenas().capacityOf(core.arenas().get("cmd").orElseThrow()));
        op.performCommand("minigame arena recommended cmd 10");
        assertEquals(10, core.arenas().get("cmd").orElseThrow().profile().recommendedPlayers());
        op.performCommand("minigame arena weight cmd 2.5");
        assertEquals(2.5, core.arenas().get("cmd").orElseThrow().profile().weight());
        op.performCommand("minigame arena name cmd Prism Hall");
        assertEquals("Prism Hall", core.arenas().get("cmd").orElseThrow().displayName());
        op.performCommand("minigame arena tag cmd add Night");
        assertTrue(core.arenas().get("cmd").orElseThrow().profile().tags().contains("night"));
        op.performCommand("minigame arena tag cmd remove night");
        assertTrue(core.arenas().get("cmd").orElseThrow().profile().tags().isEmpty());
        op.performCommand("minigame arena disable cmd");
        assertFalse(core.arenas().get("cmd").orElseThrow().enabled());
        op.performCommand("minigame arena enable cmd");
        assertTrue(core.arenas().get("cmd").orElseThrow().enabled());
        op.performCommand("minigame arena select " + TestGames.ID + " cmd");
        assertEquals("cmd", core.arenas().forcedNext(TestGames.ID));
        op.performCommand("minigame arena select " + TestGames.ID + " auto");
        assertEquals(null, core.arenas().forcedNext(TestGames.ID));
    }

    @ParameterizedTest(name = "/minigame arena {0}")
    @ValueSource(strings = {"capacity cmd 9 3", "capacity cmd 0 3", "capacity cmd a b", "capacity cmd 5", "weight cmd 0", "weight cmd -1",
            "weight cmd abc", "size cmd huge", "recommended cmd zero", "recommended cmd 0", "tag cmd add", "tag cmd add bad!tag", "preview nogame 4",
            "preview " + TestGames.ID + " x", "select nogame auto", "select " + TestGames.ID + " nosuch", "nonsense"})
    void wrongInputChangesNothing(String input) {
        registerTestGame();
        Arena before = createArena("cmd", TestGames.ID, arenaWorld, 100, 65, 100, 8);
        PlayerMock op = server.addPlayer("Op");
        op.setOp(true);
        op.performCommand("minigame arena " + input);
        assertEquals(before, core.arenas().get("cmd").orElseThrow());
        assertEquals(null, core.arenas().forcedNext(TestGames.ID));
    }

    @Test
    void thePreviewSaysWhichArenaAndWhyNotTheOthersAndChangesNothing() {
        registerTestGame();
        Arena small = createArena("pv_small", TestGames.ID, arenaWorld, 100, 65, 100, 8);
        core.arenas().put(small.withProfile(small.profile().withSize(ArenaSize.SMALL)));
        Arena big = createArena("pv_big", TestGames.ID, arenaWorld, 200, 65, 100, 8);
        core.arenas().put(big.withProfile(big.profile().withSize(ArenaSize.LARGE)));
        PlayerMock op = server.addPlayer("Op");
        op.setOp(true);
        op.performCommand("minigame arena preview " + TestGames.ID + " 20");
        StringBuilder all = new StringBuilder();
        Component c;
        while ((c = op.nextComponentMessage()) != null) {
            all.append(PlainTextComponentSerializer.plainText().serialize(c)).append('\n');
        }
        String text = all.toString();
        assertTrue(text.contains("pv_big"), text);
        assertTrue(text.contains("pv_small") && text.contains("holds at most 6"), text);
        assertFalse(core.arenas().isInUse("pv_big"), "nothing was reserved");
        assertEquals(List.of(), core.arenas().recentlyPlayed(TestGames.ID));
    }

    @Test
    void theConsoleCanManageArenasButNotTestThem() {
        registerTestGame();
        createArena("cons", TestGames.ID, arenaWorld, 100, 65, 100, 8);
        var console = server.getConsoleSender();
        server.dispatchCommand(console, "minigame arena size cons small");
        assertEquals(ArenaSize.SMALL, core.arenas().get("cons").orElseThrow().profile().size());
        server.dispatchCommand(console, "minigame arena test cons");
        assertEquals(0, core.sessions().all().size());
    }
}
