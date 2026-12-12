package com.cuffcl.arcade.qa;

import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.game.QaRequest;
import com.cuffcl.arcade.reward.EconomyRewardProvider;
import com.cuffcl.arcade.session.GameSession;
import com.cuffcl.arcade.session.SessionOptions;
import com.cuffcl.arcade.state.GameState;
import com.cuffcl.arcade.storage.ProfileData;
import com.cuffcl.arcade.support.ArcadeTestBase;
import com.cuffcl.arcade.support.GameArenas;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Staff visual QA previews are visual only, staff only, isolated from real events and clean up. */
class QaModeTest extends ArcadeTestBase {

    /** Counts every deposit the arcade tries to make. */
    static final class CountingEconomy implements EconomyRewardProvider {
        int deposits;

        @Override
        public String id() {
            return "counting";
        }

        @Override
        public boolean deposit(OfflinePlayer player, long amount) {
            deposits++;
            return true;
        }
    }

    private QaService qa() {
        return plugin.qa();
    }

    private Arena arena(String game) {
        Arena arena = GameArenas.build(game, arenaWorld, 0, 64, 0);
        core.arenas().put(arena);
        return arena;
    }

    @Test
    void malformedSoundKeysAreReportedNotThrown() {
        PlayerMock admin = staff("KeyAdmin");
        for (String input : List.of("Bad:Key!", "minecraft:", ":x", "a:b:c", "UPPER:case", "a b:c")) {
            admin.performCommand("minigame qa sound " + input);
            Component line = admin.nextComponentMessage();
            String text = line == null ? "" : PlainTextComponentSerializer.plainText().serialize(line);
            assertTrue(text.contains("Unknown sound"), input + " -> " + text);
        }
    }

    private PlayerMock staff(String name) {
        PlayerMock p = server.addPlayer(name);
        p.setOp(true);
        p.teleport(homeSpot(30.5, 70, -12.5));
        p.setGameMode(GameMode.SURVIVAL);
        p.getInventory().setItem(0, new ItemStack(Material.DIAMOND_PICKAXE));
        return p;
    }

    private GameSession qaSession(PlayerMock admin) {
        return core.sessions().sessionOf(admin);
    }

    private void runToEnd(PlayerMock admin) {
        waitUntil(() -> qaSession(admin) != null, 100);
        waitUntil(() -> qaSession(admin) == null && "world".equals(admin.getWorld().getName()), 3000);
        server.getScheduler().performTicks(5);
    }

    private static String said(PlayerMock p) {
        StringBuilder out = new StringBuilder();
        Component line;
        while ((line = p.nextComponentMessage()) != null) {
            out.append(PlainTextComponentSerializer.plainText().serialize(line)).append('\n');
        }
        return out.toString();
    }

    @Test
    void victoryPreviewPaysAndRecordsNothingAndReturnsTheAdmin() {
        arena("hot_potato");
        CountingEconomy economy = new CountingEconomy();
        core.rewards().registerEconomy(economy);
        PlayerMock admin = staff("Admin");
        ProfileData before = core.profiles().get(admin);
        int games = before.gamesPlayed;
        int wins = before.wins;
        int streak = before.streak;
        long tokens = before.tokens;

        assertTrue(qa().begin(admin, QaRequest.Kind.VICTORY, List.of("hot_potato"), null, null, false));
        GameSession session = qaSession(admin);
        assertTrue(session.isTestSession(), "QA previews are test sessions");
        runToEnd(admin);

        ProfileData after = core.profiles().get(admin);
        assertEquals(games, after.gamesPlayed, "no stats");
        assertEquals(wins, after.wins, "no wins");
        assertEquals(streak, after.streak, "no streak progress");
        assertEquals(tokens, after.tokens, "no event tokens");
        assertEquals(0, economy.deposits, "no economy payout");
        assertEquals(30.5, admin.getLocation().getX(), 1.0E-6);
        assertEquals(GameMode.SURVIVAL, admin.getGameMode());
        assertEquals(Material.DIAMOND_PICKAXE, admin.getInventory().getItem(0).getType());
        String chat = said(admin);
        assertTrue(chat.contains("Nothing was paid"), "reward presentation is marked as a preview: " + chat);
        assertTrue(chat.contains("0 temporary entities left"), "cleanup is verified after the preview: " + chat);
        assertTrue(qa().taggedEntities().isEmpty());
    }

    @Test
    void eliminationPreviewNeverEliminatesAndRestoresState() {
        arena("hot_potato");
        PlayerMock admin = staff("Admin");
        assertTrue(qa().begin(admin, QaRequest.Kind.ELIMINATION, List.of("hot_potato"), null, null, false));
        GameSession session = qaSession(admin);
        waitUntil(() -> session.state() == GameState.RUNNING, 1500);
        server.getScheduler().performTicks(40);
        assertTrue(session.isAlive(admin.getUniqueId()), "the preview shows the effect without eliminating");
        assertEquals(GameMode.SPECTATOR, admin.getGameMode(), "spectator-style transition during the preview");
        runToEnd(admin);
        assertEquals(GameMode.SURVIVAL, admin.getGameMode());
        assertFalse(admin.isInvisible());
        assertNull(admin.getSpectatorTarget());
        assertEquals(0, frozenModifiers(admin), "no freeze left on the player");
        assertTrue(qa().taggedEntities().isEmpty());
    }

    /**
     * Real playtest (local Paper, real client): in a QA test game of Hexfall the tester fell off the
     * last layer and kept falling through the void for eleven seconds, from y 115 to below -490,
     * until they stopped the run by hand, with "would be eliminated" sent every tick. A QA run never
     * eliminates, so a fall-out puts the tester back on their spawn and is reported once.
     */
    @Test
    void aTesterWhoFallsOutIsPutBackAndToldOnce() {
        Arena arena = arena("hexfall");
        PlayerMock admin = staff("Faller");
        assertTrue(qa().begin(admin, QaRequest.Kind.GAME, List.of("hexfall"), null, null, false));
        GameSession session = qaSession(admin);
        waitUntil(() -> session.state() == GameState.RUNNING, 1500);
        server.getScheduler().performTicks(45);
        while (admin.nextComponentMessage() != null) {
            // drop what the run said so far
        }
        admin.teleport(new Location(admin.getWorld(), admin.getLocation().getX(), arena.voidLevel() - 5,
                admin.getLocation().getZ()));
        server.getScheduler().performTicks(40);

        assertTrue(admin.getLocation().getY() > arena.voidLevel(), "back above the void: " + admin.getLocation());
        assertTrue(session.isAlive(admin.getUniqueId()), "still playing: QA never eliminates");
        int reports = 0;
        Component c;
        while ((c = admin.nextComponentMessage()) != null) {
            if (PlainTextComponentSerializer.plainText().serialize(c).contains("would be eliminated")) {
                reports++;
            }
        }
        assertEquals(1, reports, "the fall is reported once, not every tick");
        qa().stop(admin);
        waitUntil(() -> qaSession(admin) == null && "world".equals(admin.getWorld().getName()), 3000);
    }

    @Test
    void cinematicPreviewPlaysTheIntroAndReleasesTheCamera() {
        arena("core_collapse");
        PlayerMock admin = staff("Admin");
        admin.setAllowFlight(true);
        admin.setFlying(true);
        assertTrue(qa().begin(admin, QaRequest.Kind.CINEMATIC, List.of("corecollapse"), null, null, false));
        GameSession session = qaSession(admin);
        assertTrue(session != null, "preview started: " + said(admin));
        waitUntil(() -> session.state() == GameState.CINEMATIC, 1500);
        assertEquals(GameMode.SPECTATOR, admin.getGameMode(), "the admin rides the intro camera");
        assertFalse(session.state() == GameState.RUNNING);
        runToEnd(admin);
        assertNull(admin.getSpectatorTarget(), "not attached to the camera");
        assertEquals(GameMode.SURVIVAL, admin.getGameMode());
        assertTrue(admin.getAllowFlight() && admin.isFlying(), "flight restored");
        assertEquals(0, frozenModifiers(admin));
        assertTrue(qa().taggedEntities().isEmpty(), "no camera or scene entity left");
    }

    @Test
    void fullRunPlaysEveryPhaseInOrderAndPaysNothing() {
        arena("hot_potato");
        CountingEconomy economy = new CountingEconomy();
        core.rewards().registerEconomy(economy);
        PlayerMock admin = staff("Admin");
        int games = core.profiles().get(admin).gamesPlayed;
        assertTrue(qa().begin(admin, QaRequest.Kind.FULL, List.of("hotpotato"), null, null, false));
        GameSession session = qaSession(admin);
        assertTrue(session != null && session.isTestSession(), "a QA test session");
        List<GameState> seen = new ArrayList<>();
        // waitUntil also gives the snapshot thread time between ticks
        waitUntil(() -> {
            GameState state = session.state();
            if (seen.isEmpty() || seen.get(seen.size() - 1) != state) {
                seen.add(state);
            }
            return state == GameState.CLOSED;
        }, 20 * 60 * 3);
        waitUntil(() -> qaSession(admin) == null && "world".equals(admin.getWorld().getName()), 3000);
        server.getScheduler().performTicks(5);
        List<GameState> order = List.of(GameState.LOADING, GameState.CINEMATIC, GameState.COUNTDOWN,
                GameState.RUNNING, GameState.OVERTIME, GameState.FINISHING);
        int at = 0;
        for (GameState state : seen) {
            if (at < order.size() && state == order.get(at)) {
                at++;
            }
        }
        assertEquals(order.size(), at, "every phase in order, saw " + seen);
        assertEquals(games, core.profiles().get(admin).gamesPlayed, "no stats");
        assertEquals(0, economy.deposits, "no economy payout");
        assertEquals(GameMode.SURVIVAL, admin.getGameMode());
        assertEquals(0, frozenModifiers(admin));
        assertTrue(qa().taggedEntities().isEmpty(), "nothing left behind");
    }

    @Test
    void normalPlayersCannotUseQa() {
        PlayerMock player = server.addPlayer("Player");
        player.setOp(false);
        player.performCommand("minigame qa cinematic all");
        String chat = said(player);
        assertTrue(chat.toLowerCase().contains("permission"), chat);
        assertNull(core.sessions().sessionOf(player));
        assertTrue(core.sessions().all().isEmpty(), "nothing was started");
    }

    @Test
    void qaCannotStartDuringALiveMatch() {
        arena("hot_potato");
        PlayerMock admin = staff("Admin");
        GameSession live = plugin.scheduler().startNow("hot_potato", null, new SessionOptions(false, 30, "test")).session();
        assertEquals(GameSession.JoinOutcome.JOINED, live.join(admin));
        assertFalse(qa().begin(admin, QaRequest.Kind.OVERTIME, List.of("hot_potato"), null, null, false));
        assertTrue(said(admin).contains("live match"));
        assertEquals(live, core.sessions().sessionOf(admin), "still in the real event");
    }

    @Test
    void qaSessionsAreClosedToTheProductionQueueBothWays() {
        arena("hot_potato");
        PlayerMock admin = staff("Admin");
        PlayerMock player = server.addPlayer("Player");
        player.teleport(homeSpot(1.5, 70, 1.5));
        assertTrue(qa().begin(admin, QaRequest.Kind.OVERTIME, List.of("hot_potato"), null, null, false));
        GameSession session = qaSession(admin);
        assertEquals(GameState.QUEUEING, session.state());
        player.performCommand("join");
        assertNull(core.sessions().sessionOf(player), "nobody can join a QA preview");
        assertFalse(core.sessions().openQueue(null).isPresent(), "QA previews never appear as open events");
        assertEquals(GameSession.JoinOutcome.ALREADY_QUEUED, session.join(admin));
        admin.performCommand("join");
        assertEquals(session, core.sessions().sessionOf(admin), "the QA admin cannot drift into a real queue");
        runToEnd(admin);
    }

    @Test
    void cleanupRemovesOnlyOrphanedArcadeEntities() {
        Location at = new Location(arenaWorld, 5, 70, 5);
        ItemDisplay unrelated = arenaWorld.spawn(at, ItemDisplay.class);
        ItemDisplay orphan = arenaWorld.spawn(at, ItemDisplay.class);
        orphan.getPersistentDataContainer().set(core.entityTag(), PersistentDataType.STRING, "gone-session");
        assertEquals(1, qa().taggedEntities().size());
        assertTrue(qa().taggedEntities().get(0).orphan());
        assertEquals(1, qa().cleanupOrphans());
        assertTrue(unrelated.isValid(), "untagged entities are never touched");
        assertFalse(orphan.isValid());
    }

    @Test
    void soundTesterResolvesIdsAndPackKeysAndSaysWhatPlayed() {
        PlayerMock admin = staff("Admin");
        assertTrue(qa().findSoundId("voice.prefix_simon_says").isPresent());
        assertEquals("voice.cmd_jump", qa().findSoundId("arcade:simon_voice.cmd_jump").orElseThrow());
        assertEquals("voice.let_the_games_begin", qa().findSoundId("arcade:simon.let_the_games_begin").orElseThrow(),
                "earlier key still found");
        assertEquals("voice.cmd_jump", qa().findSoundId("arcade:simon.jump").orElseThrow(),
                "Simon's old single-word clip finds the line that replaced it");
        assertEquals("voice.word_then", qa().findSoundId("arcade:simon_says.then").orElseThrow());
        assertEquals("voice.prefix_simon_says", qa().findSoundId("arcade:simon.simon_says").orElseThrow());
        assertEquals("SIMON SAYS", QaService.category("voice.wrong"));
        assertEquals("BALLEY", QaService.category("blast.deflect"));
        assertEquals("GLOBAL", QaService.category("victory"));
        assertEquals("GLOBAL", QaService.category("elimination.self"));
        qa().playSound(admin, "voice.prefix_simon_says", false, false);
        String chat = said(admin);
        assertTrue(chat.contains("FALLBACK") && chat.contains("do not have the pack") && chat.contains("CUSTOM AVAILABLE"),
                "without the pack the fallback is played, named and the pack status shown: " + chat);
        qa().playSound(admin, "voice.prefix_simon_says", false, true);
        assertTrue(said(admin).contains("CUSTOM"), "the custom sound can be previewed on demand");
        for (String category : QaService.CATEGORIES) {
            assertFalse(qa().soundsIn(category).isEmpty(), category);
        }
    }

    @Test
    void gameNamesResolveWithOrWithoutUnderscores() {
        assertEquals(List.of("hot_potato"), qa().resolveGames("hotpotato"));
        assertEquals(List.of("hot_potato"), qa().resolveGames("hot_potato"));
        assertEquals(11, qa().resolveGames("all").size());
        assertTrue(qa().resolveGames("nope").isEmpty());
    }

    private static int frozenModifiers(PlayerMock p) {
        int n = 0;
        for (Attribute a : List.of(Attribute.MOVEMENT_SPEED, Attribute.JUMP_STRENGTH)) {
            var instance = p.getAttribute(a);
            if (instance != null) {
                n += (int) instance.getModifiers().stream().filter(m -> m.getKey().getNamespace().equals("arcade")).count();
            }
        }
        return n;
    }
}
