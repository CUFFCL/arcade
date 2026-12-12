package com.cuffcl.arcade.arena;

import com.cuffcl.arcade.scheduler.EventScheduler;
import com.cuffcl.arcade.session.GameSession;
import com.cuffcl.arcade.session.SessionOptions;
import com.cuffcl.arcade.state.GameState;
import com.cuffcl.arcade.support.ArcadeTestBase;
import com.cuffcl.arcade.support.TestGames;
import com.cuffcl.arcade.util.Cuboid;
import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Arena choice in real sessions: the lock-in, reservations, fallbacks, commands and migration. */
class SmartArenaSessionTest extends ArcadeTestBase {

    private int nextX = 200;

    private Arena sized(String id, ArenaSize size, int min, int max) {
        registerTestGame();
        Arena plain = createArena(id, TestGames.ID, arenaWorld, nextX, 65, 100, 8);
        nextX += 40;
        Arena arena = plain.withProfile(plain.profile().withSize(size).withCapacity(min, max));
        core.arenas().put(arena);
        return arena;
    }

    private void threeSizes() {
        sized("small_a", ArenaSize.SMALL, 2, 6);
        sized("medium_a", ArenaSize.MEDIUM, 7, 14);
        sized("large_a", ArenaSize.LARGE, 15, 30);
    }

    private List<PlayerMock> players(int count) {
        List<PlayerMock> out = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            PlayerMock p = server.addPlayer("P" + i + "x" + server.getOnlinePlayers().size());
            p.teleport(homeSpot(i * 2 + 0.5, 70, 0.5));
            out.add(p);
        }
        return out;
    }

    private EventScheduler scheduler() {
        return plugin.scheduler();
    }

    private GameSession open() {
        EventScheduler.StartResult r = scheduler().startNow(TestGames.ID, null, new SessionOptions(false, 1, "test"));
        assertTrue(r.ok(), () -> "started: " + r.errorKey());
        return r.session();
    }

    private void finish(GameSession session) {
        session.stop(GameSession.StopReason.ADMIN);
        waitUntil(() -> session.state() == GameState.CLOSED, 800);
    }

    private String lockedArenaFor(int players) {
        GameSession session = open();
        for (PlayerMock p : players(players)) {
            session.join(p);
        }
        waitUntil(session::isArenaLocked, 200);
        assertTrue(session.isArenaLocked(), "locked in");
        String id = session.arenaId();
        finish(session);
        return id;
    }

    @Test
    void theArenaIsChosenForTheRealPlayerCountWhenTheQueueCloses() {
        threeSizes();
        TestGames.SCRIPT.eliminateAtTick = 100_000;
        assertEquals("small_a", lockedArenaFor(4));
        assertEquals("medium_a", lockedArenaFor(10));
        assertEquals("large_a", lockedArenaFor(20));
    }

    @Test
    void onlyTheChosenArenaIsHeldAndItIsFreedAfterwards() {
        threeSizes();
        TestGames.SCRIPT.eliminateAtTick = 100_000;
        GameSession session = open();
        assertEquals(1, heldCount(), "one arena held while the queue is open");
        String held = session.arenaId();
        assertEquals("small_a", held, "the smallest, so the larger ones stay free");
        for (PlayerMock p : players(10)) {
            session.join(p);
        }
        waitUntil(session::isArenaLocked, 200);
        assertEquals("medium_a", session.arenaId());
        assertFalse(core.arenas().isInUse(held), "the one held in the queue was let go");
        assertTrue(core.arenas().isInUse("medium_a"));
        assertEquals(1, heldCount());
        finish(session);
        assertEquals(0, heldCount(), "released after the match");
    }

    private long heldCount() {
        return core.arenas().all().stream().filter(a -> core.arenas().isInUse(a.id())).count();
    }

    @Test
    void thePlayerCountAtTheLockInDecidesNotThePeakInTheQueue() {
        threeSizes();
        TestGames.SCRIPT.eliminateAtTick = 100_000;
        GameSession session = open();
        List<PlayerMock> everyone = players(10);
        for (PlayerMock p : everyone) {
            session.join(p);
        }
        for (PlayerMock p : everyone.subList(4, 10)) {
            assertTrue(session.leaveQueue(p));
        }
        waitUntil(session::isArenaLocked, 200);
        assertEquals("small_a", session.arenaId(), "four players stayed");
        finish(session);
    }

    @Test
    void afterTheLockInTheArenaNeverChangesWhoeverLeaves() {
        threeSizes();
        TestGames.SCRIPT.eliminateAtTick = 100_000;
        GameSession session = open();
        List<PlayerMock> everyone = players(10);
        for (PlayerMock p : everyone) {
            session.join(p);
        }
        waitForState(session, GameState.RUNNING, 1200);
        assertEquals("medium_a", session.arenaId());
        for (PlayerMock p : everyone.subList(3, 10)) {
            session.leave(p);
        }
        for (int i = 0; i < 40; i++) {
            server.getScheduler().performOneTick();
        }
        assertEquals("medium_a", session.arenaId(), "three left playing, same arena");
        finish(session);
    }

    @Test
    void thereAreNeverMorePlayersThanTheLargestFreeArenaHolds() {
        sized("tiny", ArenaSize.SMALL, 2, 4);
        TestGames.SCRIPT.eliminateAtTick = 100_000;
        GameSession session = open();
        assertEquals(4, session.maxPlayers());
        List<PlayerMock> everyone = players(6);
        int joined = 0;
        for (PlayerMock p : everyone) {
            if (session.join(p) == GameSession.JoinOutcome.JOINED) {
                joined++;
            }
        }
        assertEquals(4, joined, "the queue is full at four, and starts");
        waitUntil(session::isArenaLocked, 200);
        assertEquals(4, session.participants().size());
        finish(session);
    }

    @Test
    void whenTheBigArenaIsTakenThePlayersWhoFitPlayAndTheRestAreToldTheEventIsFull() {
        sized("small_a", ArenaSize.SMALL, 2, 6);
        sized("big", ArenaSize.LARGE, 7, 30);
        TestGames.SCRIPT.eliminateAtTick = 100_000;
        GameSession session = open();
        List<PlayerMock> everyone = players(10);
        assertEquals(30, session.maxPlayers());
        for (PlayerMock p : everyone) {
            session.join(p);
        }
        assertTrue(core.arenas().lock("big"), "something else reserves the big arena before the lock-in");
        waitUntil(session::isArenaLocked, 200);
        assertEquals("small_a", session.arenaId());
        assertEquals(6, session.participants().size(), "never more than it holds");
        assertTrue(everyone.get(9).nextComponentMessage() != null, "the last one in the queue was told");
        assertEquals(null, core.sessions().sessionOf(everyone.get(9)), "and is free to do something else");
        finish(session);
        core.arenas().release("big");
    }

    @Test
    void whenNoArenaIsLeftTheEventStopsWithAMessageAndMovesNobody() {
        sized("only", ArenaSize.SMALL, 2, 6);
        TestGames.SCRIPT.eliminateAtTick = 100_000;
        GameSession session = open();
        List<PlayerMock> everyone = players(4);
        Location before = everyone.get(0).getLocation();
        for (PlayerMock p : everyone) {
            session.join(p);
        }
        core.arenas().put(core.arenas().get("only").orElseThrow().withEnabled(false));
        waitUntil(() -> session.state() == GameState.CLOSED, 300);
        assertEquals(GameState.CLOSED, session.state());
        assertEquals(0, session.participants().size());
        assertEquals(before, everyone.get(0).getLocation(), "nobody was moved");
        assertEquals(null, core.sessions().sessionOf(everyone.get(0)), "nobody is stuck in the event");
        assertFalse(core.arenas().isInUse("only"), "the arena is free again");
    }

    @Test
    void twoEventsCannotReserveTheSameArena() {
        sized("only", ArenaSize.ANY, 0, 0);
        TestGames.SCRIPT.eliminateAtTick = 100_000;
        GameSession first = open();
        assertEquals("only", first.arenaId());
        EventScheduler.StartResult second = scheduler().startNow(TestGames.ID, null, SessionOptions.test("staff"));
        assertFalse(second.ok(), "there is no second arena");
        assertEquals("start.no-arena", second.errorKey());
        EventScheduler.StartResult named = scheduler().startNow(TestGames.ID, "only", SessionOptions.test("staff"));
        assertEquals("start.arena-busy", named.errorKey());
        finish(first);
    }

    @Test
    void arenasThatShareBlocksCannotBeReservedTogether() {
        registerTestGame();
        Arena one = createArena("one", TestGames.ID, arenaWorld, 500, 65, 100, 8);
        Arena two = createArena("two", TestGames.ID, arenaWorld, 505, 65, 100, 8);
        Arena apart = createArena("apart", TestGames.ID, arenaWorld, 600, 65, 100, 8);
        assertTrue(one.overlaps(two));
        assertFalse(one.overlaps(apart));
        assertTrue(core.arenas().lock("one"));
        assertFalse(core.arenas().lock("two"), "same blocks");
        assertFalse(core.arenas().available(TestGames.ID).contains(two));
        assertTrue(core.arenas().lock("apart"));
        core.arenas().release("one");
        assertTrue(core.arenas().lock("two"));
        core.arenas().release("two");
        core.arenas().release("apart");
    }

    @Test
    void aDisabledArenaOrOneInAMissingWorldIsNotChosen() {
        threeSizes();
        core.arenas().put(core.arenas().get("medium_a").orElseThrow().withEnabled(false));
        ArenaManager.Decision d = core.arenas().select(TestGames.ID, 10, null, new Random(1));
        assertNotEquals("medium_a", d.arena().map(Arena::id).orElse(""));
        assertEquals("disabled", d.rejected().get("medium_a"));
        Arena elsewhere = new Arena("elsewhere", TestGames.ID, "no_such_world", true, new ArenaPoint(0.5, 65, 0.5, 0, 0),
                Cuboid.of(-8, 60, -8, 8, 80, 8), new ArenaPoint(0.5, 70, 0.5, 0, 0),
                Map.of(), Map.of(), Map.of());
        core.arenas().put(elsewhere);
        d = core.arenas().select(TestGames.ID, 4, null, new Random(1));
        assertTrue(d.rejected().get("elsewhere").contains("no_such_world"), "" + d.rejected());
    }

    @Test
    void anArenaWithImpossibleCapacityIsInvalidAndNotChosen() {
        registerTestGame();
        Arena plain = createArena("bad", TestGames.ID, arenaWorld, 700, 65, 100, 8);
        Arena bad = plain.withProfile(plain.profile().withCapacity(10, 4));
        core.arenas().put(bad);
        assertFalse(core.arenas().validate(bad).isValid());
        assertFalse(core.arenas().available(TestGames.ID).contains(bad));
        Arena tooFew = plain.withProfile(plain.profile().withCapacity(1, 1));
        assertFalse(core.arenas().validate(tooFew).isValid(), "cannot even hold the game's minimum");
    }

    @Test
    void aNamedArenaIsKeptButNeverOverfilled() {
        threeSizes();
        TestGames.SCRIPT.eliminateAtTick = 100_000;
        EventScheduler.StartResult r = scheduler().startNow(TestGames.ID, "small_a", new SessionOptions(false, 1, "staff"));
        assertTrue(r.ok());
        GameSession session = r.session();
        assertEquals(6, session.maxPlayers());
        for (PlayerMock p : players(9)) {
            session.join(p);
        }
        waitUntil(session::isArenaLocked, 200);
        assertEquals("small_a", session.arenaId());
        assertEquals(6, session.participants().size());
        finish(session);
    }

    @Test
    void theNextEventUsesTheArenaStaffSelectedOnce() {
        threeSizes();
        TestGames.SCRIPT.eliminateAtTick = 100_000;
        core.arenas().forceNext(TestGames.ID, "large_a");
        GameSession session = open();
        assertEquals("large_a", session.arenaId());
        assertTrue(session.isArenaFixed());
        finish(session);
        GameSession next = open();
        assertFalse(next.isArenaFixed(), "only once");
        finish(next);
    }

    @Test
    void theLastArenaIsNotUsedAgainWhileAnotherFits() {
        registerTestGame();
        sized("a", ArenaSize.SMALL, 2, 6);
        sized("b", ArenaSize.SMALL, 2, 6);
        TestGames.SCRIPT.eliminateAtTick = 100_000;
        Set<String> seen = new HashSet<>();
        String last = null;
        for (int i = 0; i < 6; i++) {
            String id = lockedArenaFor(3);
            assertNotEquals(last, id, "round " + i);
            last = id;
            seen.add(id);
        }
        assertEquals(2, seen.size());
    }

    @Test
    void withSelectionOffTheArenaPickedAtTheStartIsKept() throws Exception {
        threeSizes();
        File config = new File(plugin.getDataFolder(), "config.yml");
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(config);
        yaml.set("arena-selection.enabled", false);
        yaml.save(config);
        core.config().loadNow();
        TestGames.SCRIPT.eliminateAtTick = 100_000;
        GameSession session = open();
        assertTrue(session.isArenaFixed());
        finish(session);
    }

    @Test
    void perGameRangesFromGamesYmlApply() throws Exception {
        File file = new File(plugin.getDataFolder(), "games.yml");
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        yaml.set("games.hot_potato.arena-selection.size-ranges.SMALL.min-players", 2);
        yaml.set("games.hot_potato.arena-selection.size-ranges.SMALL.max-players", 9);
        yaml.set("games.hot_potato.arena-selection.missing-size-policy", "STRICT");
        yaml.save(file);
        core.config().loadNow();
        Arena plain = createArena("hp_small", "hot_potato", arenaWorld, 800, 65, 100, 8);
        core.arenas().put(plain.withProfile(plain.profile().withSize(ArenaSize.SMALL)));
        assertEquals(new ArenaManager.Capacity(2, 9), core.arenas().capacityOf(core.arenas().get("hp_small").orElseThrow()));
        assertTrue(core.arenas().select("hot_potato", 9, null, new Random(1)).arena().isPresent());
        assertTrue(core.arenas().select("hot_potato", 10, null, new Random(1)).arena().isEmpty());
    }

    @Test
    void aWrongSizeRangeInTheConfigIsReportedAndTheDefaultUsed() throws Exception {
        File config = new File(plugin.getDataFolder(), "config.yml");
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(config);
        yaml.set("arena-selection.default-size-ranges.SMALL.min-players", 9);
        yaml.set("arena-selection.default-size-ranges.SMALL.max-players", 3);
        yaml.set("arena-selection.default-size-ranges.HUGE.max-players", 3);
        yaml.save(config);
        var snapshot = core.config().loadNow();
        assertEquals(6, snapshot.settings().arenaSelection().ranges().get(ArenaSize.SMALL).max());
        assertTrue(snapshot.issues().all().size() >= 2, "both reported: " + snapshot.issues().all());
    }

    // ------------------------------------------------------------------ migration

    private static final String OLD_ARENA = String.join("\n",
            "arenas:",
            "  old_tiles:",
            "    game: pulse_tiles",
            "    world: arcade",
            "    enabled: true",
            "    center: 300.500,101.000,0.500,10.0,5.0",
            "    bounds: 288,96,-12,312,118,12",
            "    spectator: 300.500,110.000,-13.500,0.0,0.0",
            "    points:",
            "      spawns:",
            "      - 290.500,101.000,0.500,0.0,0.0",
            "    regions:",
            "      tile_red:",
            "      - 290,100,-10,294,100,-6",
            "      - 305,100,-5,309,100,-1",
            "    options:",
            "      capture-radius: 4.0",
            "  old_off:",
            "    game: hot_potato",
            "    world: arcade",
            "    enabled: false",
            "    center: 0.500,101.000,0.500,0.0,0.0",
            "    bounds: -12,96,-12,12,118,12",
            "    spectator: 0.500,110.000,-13.500,0.0,0.0",
            "");

    @Test
    void arenasFromBeforeSizesKeepEveryValueAndAreRewrittenOnceWithABackup() throws Exception {
        File file = new File(plugin.getDataFolder(), "arenas.yml");
        Files.writeString(file.toPath(), OLD_ARENA);
        File backup = new File(plugin.getDataFolder(), "arenas.yml.pre-size-system.bak");
        Files.deleteIfExists(backup.toPath());
        core.arenas().loadNow();

        Arena tiles = core.arenas().get("old_tiles").orElseThrow();
        assertEquals("pulse_tiles", tiles.gameId());
        assertEquals("arcade", tiles.worldName());
        assertTrue(tiles.enabled());
        assertEquals(300.5, tiles.center().x());
        assertEquals(288, tiles.bounds().minX());
        assertEquals(1, tiles.spawns().size());
        assertEquals(2, tiles.regions("tile_red").size());
        assertEquals(4.0, tiles.option("capture-radius", 0));
        assertEquals(ArenaSize.ANY, tiles.profile().size());
        assertFalse(core.arenas().get("old_off").orElseThrow().enabled(), "disabled stays disabled");

        var settings = core.config().current().game("pulse_tiles");
        assertEquals(new ArenaManager.Capacity(settings.minPlayers(), settings.maxPlayers()), core.arenas().capacityOf(tiles),
                "it takes every player count its game allows, as it did");

        assertTrue(backup.exists(), "the old file is kept");
        assertEquals(OLD_ARENA, Files.readString(backup.toPath()));
        YamlConfiguration saved = YamlConfiguration.loadConfiguration(file);
        assertEquals(ArenaProfile.CURRENT_VERSION, saved.getInt("arenas.old_tiles.setup-version"));
        assertEquals("ANY", saved.getString("arenas.old_tiles.size"));
        assertEquals("288,96,-12,312,118,12", saved.getString("arenas.old_tiles.bounds"));
        assertEquals(List.of("290,100,-10,294,100,-6", "305,100,-5,309,100,-1"), saved.getStringList("arenas.old_tiles.regions.tile_red"));

        core.arenas().loadNow();
        Arena again = core.arenas().get("old_tiles").orElseThrow();
        assertEquals(tiles, again, "a second load changes nothing");
        assertEquals(OLD_ARENA, Files.readString(backup.toPath()), "the backup is not overwritten");
    }

    @Test
    void aSizedArenaSurvivesASaveAndLoad() throws Exception {
        registerTestGame();
        Arena plain = createArena("full", TestGames.ID, arenaWorld, 900, 65, 100, 8);
        Arena full = plain.withProfile(new ArenaProfile("Prism Hall", ArenaSize.LARGE, 12, 40, 25, 2.5, Set.of("night", "indoor"),
                ArenaProfile.CURRENT_VERSION));
        core.arenas().put(full);
        core.arenas().save().join();
        core.arenas().loadNow();
        Arena loaded = core.arenas().get("full").orElseThrow();
        assertEquals(full.profile(), loaded.profile());
        assertEquals("Prism Hall", loaded.displayName());
    }

    @Test
    void anUnreadableEntryStopsTheRewriteSoNothingIsLost() throws Exception {
        File file = new File(plugin.getDataFolder(), "arenas.yml");
        String broken = OLD_ARENA + "  broken:\n    game: hot_potato\n";
        Files.writeString(file.toPath(), broken);
        core.arenas().loadNow();
        assertTrue(core.arenas().get("old_tiles").isPresent());
        assertEquals(broken, Files.readString(file.toPath()), "the entry that failed to load is still in the file");
    }

    @Test
    void anUnknownSizeInTheFileSkipsThatArenaWithAReason() throws Exception {
        File file = new File(plugin.getDataFolder(), "arenas.yml");
        Files.writeString(file.toPath(), OLD_ARENA.replace("    enabled: true", "    enabled: true\n    size: GIGANTIC\n    setup-version: 2"));
        core.arenas().loadNow();
        assertNull(core.arenas().get("old_tiles").orElse(null));
        assertTrue(core.arenas().get("old_off").isPresent());
    }

    @Test
    void aDisplayNameFallsBackToTheIdInWords() {
        registerTestGame();
        Arena a = createArena("prism_lab-03", TestGames.ID, arenaWorld, 950, 65, 100, 8);
        assertEquals("Prism Lab 03", a.displayName());
    }
}
