package com.cuffcl.arcade.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.cinematic.CinematicPreference;
import com.cuffcl.arcade.fx.EffectsProfile;
import com.cuffcl.arcade.game.games.BuiltinGames;
import com.cuffcl.arcade.reward.studio.StudioConfig;
import com.cuffcl.arcade.storage.ProfileData;
import com.cuffcl.arcade.storage.SqlDialect;
import com.cuffcl.arcade.storage.SqlStorageBackend;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import java.util.logging.Logger;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The lineup is eleven games: Sky Sweep was removed and BlastBall became Balley. Installations from earlier
 * versions keep their settings, rewards, arenas and statistics.
 */
class LegacyGamesTest {

    @TempDir
    Path dir;

    @Test
    void elevenGamesAreRegisteredWithBalleyAndWithoutSkySweep() {
        GameRegistry registry = new GameRegistry();
        BuiltinGames.registerAll(registry);
        assertEquals(List.of("hot_potato", "balley", "pulse_tiles", "hexfall", "beacon_blitz", "core_collapse", "meteor_panic",
                "simon_says", "void_gaze", "rift_run", "time_bomb"), registry.all().stream().map(GameDefinition::id).toList());
        assertTrue(registry.find("sky_sweep").isEmpty(), "Sky Sweep is gone");
        assertEquals("balley", registry.find("blast_ball").orElseThrow().id(), "the old id still finds Balley");
        assertEquals("balley", registry.find("BlastBall").orElseThrow().id());
        assertEquals("Balley", registry.find("balley").orElseThrow().displayName());
    }

    @Test
    void oldBlastBallSettingsApplyToBalleyAndSkySweepSettingsAreIgnored() throws Exception {
        YamlConfiguration games = new YamlConfiguration();
        games.loadFromString("""
                games:
                  blast_ball:
                    weight: 33
                    tuning:
                      base-speed: 0.5
                      retarget-delay-ticks: 6
                  sky_sweep:
                    weight: 10
                  hexfall:
                    weight: 5
                """);
        List<String> notes = LegacyGames.adapt("games.yml", games);
        assertEquals(33, games.getInt("games.balley.weight"));
        assertEquals(0.5, games.getDouble("games.balley.tuning.base-speed"));
        assertFalse(games.contains("games.blast_ball"));
        assertFalse(games.contains("games.sky_sweep"));
        assertEquals(5, games.getInt("games.hexfall.weight"), "other games untouched");
        assertEquals(2, notes.size(), notes.toString());
    }

    @Test
    void aBalleySectionThatIsAlreadyThereWins() throws Exception {
        YamlConfiguration games = new YamlConfiguration();
        games.loadFromString("games:\n  blast_ball:\n    weight: 33\n  balley:\n    weight: 7\n");
        LegacyGames.adapt("games.yml", games);
        assertEquals(7, games.getInt("games.balley.weight"));
        assertFalse(games.contains("games.blast_ball"));
    }

    @Test
    void oldTextsAreNotCarriedOverSoBalleyIsNamedBalley() throws Exception {
        YamlConfiguration messages = new YamlConfiguration();
        messages.loadFromString("games:\n  blast_ball:\n    name: BlastBall\n  sky_sweep:\n    name: Sky Sweep\n  hexfall:\n    name: Hexfall\n");
        LegacyGames.adapt("messages.yml", messages);
        assertFalse(messages.contains("games.blast_ball"));
        assertFalse(messages.contains("games.balley"), "the bundled Balley texts apply");
        assertFalse(messages.contains("games.sky_sweep"));
        assertEquals("Hexfall", messages.getString("games.hexfall.name"));
    }

    @Test
    void rewardStudioRewardsOfBlastBallBelongToBalley() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString("""
                games:
                  blast_ball:
                    use-defaults: false
                  sky_sweep:
                    use-defaults: false
                """);
        List<String> issues = new ArrayList<>();
        StudioConfig config = StudioConfig.load(yaml, issues);
        assertFalse(config.scope("balley").useDefaults(), "carried over to Balley");
        assertTrue(config.scopes().containsKey("sky_sweep"), "a removed game's rewards stay in the file");
        assertFalse(config.scopes().containsKey("blast_ball"));
        assertTrue(issues.isEmpty(), issues.toString());
    }

    @Test
    void statisticsOfBlastBallBecomeBalleyStatisticsAndOthersAreKept() throws Exception {
        String url = "jdbc:sqlite:" + dir.resolve("stats.db");
        SqlStorageBackend fresh = new SqlStorageBackend(SqlDialect.SQLITE, url, new Properties(), "arcade_", Logger.getLogger("test"));
        fresh.init();
        fresh.close();
        UUID id = UUID.randomUUID();
        // the database of an earlier version: schema 2, with BlastBall and Sky Sweep rows and a match log
        try (Connection c = DriverManager.getConnection(url); Statement st = c.createStatement()) {
            st.execute("UPDATE arcade_schema SET version = 2");
            st.execute("INSERT INTO arcade_players (uuid, name, games, wins) VALUES ('" + id + "', 'Alex', 9, 4)");
            st.execute("INSERT INTO arcade_game_stats (uuid, game, games, wins, top3, best) VALUES ('" + id + "', 'blast_ball', 5, 3, 4, 1)");
            st.execute("INSERT INTO arcade_game_stats (uuid, game, games, wins, top3, best) VALUES ('" + id + "', 'sky_sweep', 4, 1, 2, 1)");
            st.execute("INSERT INTO arcade_cinematics_seen (uuid, game) VALUES ('" + id + "', 'blast_ball')");
            st.execute("INSERT INTO arcade_matches (session_id, game, arena, started, ended, players, winner, seed, outcome) "
                    + "VALUES ('m1', 'blast_ball', 'a', 1, 2, 3, NULL, 4, 'WIN')");
        }
        SqlStorageBackend upgraded = new SqlStorageBackend(SqlDialect.SQLITE, url, new Properties(), "arcade_", Logger.getLogger("test"));
        upgraded.init();
        assertEquals(3, upgraded.schemaVersion());
        ProfileData p = upgraded.loadProfile(id, "Alex", CinematicPreference.FIRST, EffectsProfile.NORMAL);
        assertEquals(9, p.gamesPlayed);
        assertEquals(5, p.game("balley").played);
        assertEquals(3, p.game("balley").wins);
        assertEquals(4, p.game("sky_sweep").played, "a removed game's statistics are kept");
        assertFalse(p.games.containsKey("blast_ball"));
        upgraded.close();
        try (Connection c = DriverManager.getConnection(url); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT game FROM arcade_matches WHERE session_id = 'm1'")) {
            assertTrue(rs.next());
            assertEquals("blast_ball", rs.getString(1), "the match log keeps what was played at the time");
        }
    }
}
