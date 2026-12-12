package com.cuffcl.arcade.config;

import com.cuffcl.arcade.fx.SoundService;
import com.cuffcl.arcade.game.GameDefinition;
import com.cuffcl.arcade.game.games.BuiltinGames;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonVoiceLibrary;
import com.cuffcl.arcade.support.TestResources;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The bundled default files must parse without a single warning. */
class DefaultConfigTest {

    static YamlConfiguration bundled(String name) throws Exception {
        return TestResources.bundled(name);
    }

    @Test
    void configYmlParsesCleanly() throws Exception {
        ConfigIssues issues = new ConfigIssues();
        ArcadeSettings s = ArcadeSettings.load(new ConfigReader(bundled("config.yml"), "config.yml", issues));
        assertTrue(issues.isEmpty(), issues.all().toString());
        assertEquals(10, s.scheduler().minIntervalMinutes());
        assertEquals(20, s.scheduler().maxIntervalMinutes());
        assertEquals(10, s.session().loadingMaxSeconds(), "players get up to 10 s to load the arena");
        assertEquals(300, s.session().hardCapSeconds());
        assertEquals(120, s.effects().particleBudgetPerTick(), "bundled and built-in budget agree");
        assertFalse(s.debug(), "debug must be off in the shipped configuration");
        assertEquals(ArcadeSettings.StorageType.SQLITE, s.storage().type());
    }

    @Test
    void rewardsYmlParsesCleanly() throws Exception {
        ConfigIssues issues = new ConfigIssues();
        RewardSettings r = RewardSettings.load(new ConfigReader(bundled("rewards.yml"), "rewards.yml", issues));
        assertTrue(issues.isEmpty(), issues.all().toString());
        assertEquals(1500, r.placement(1).currency());
        assertEquals(900, r.placement(2).currency());
        assertEquals(500, r.placement(3).currency());
        assertEquals(100, r.participation().currency());
        assertEquals(150, r.winnerBonus().battlePassXp());
        assertEquals(1, r.winnerBonus().tokens());
        assertEquals(5, r.streak().bonusFor(1));
        assertEquals(15, r.streak().bonusFor(3));
        assertEquals(4, r.streak().mysteryAt());
    }

    @Test
    void gamesYmlHasEveryGameWithValidTuning() throws Exception {
        YamlConfiguration yaml = bundled("games.yml");
        ConfigIssues issues = new ConfigIssues();
        ConfigReader games = new ConfigReader(yaml, "games.yml", issues).child("games");
        Set<String> ids = BuiltinGames.definitions().stream().map(GameDefinition::id).collect(Collectors.toSet());
        assertEquals(11, ids.size());
        assertEquals(ids, games.keys());
        for (GameDefinition def : BuiltinGames.definitions()) {
            ConfigReader g = games.child(def.id());
            Object tuning = def.tuningParser().apply(g.child("tuning"));
            assertNotNull(tuning, def.id() + " tuning");
            assertTrue(g.getDouble("weight", -1, 0, 1000) >= 0);
        }
        assertTrue(issues.isEmpty(), issues.all().toString());
    }

    @Test
    void invalidValuesFallBackWithUsefulWarnings() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("scheduler.min-interval-minutes", -5);
        yaml.set("scheduler.max-interval-minutes", "soon");
        yaml.set("effects.default-profile", "ULTRA");
        yaml.set("storage.table-prefix", "bad prefix;");
        ConfigIssues issues = new ConfigIssues();
        ArcadeSettings s = ArcadeSettings.load(new ConfigReader(yaml, "config.yml", issues));
        assertEquals(10, s.scheduler().minIntervalMinutes());
        assertEquals(20, s.scheduler().maxIntervalMinutes());
        assertEquals("arcade_", s.storage().tablePrefix());
        assertEquals(120, s.effects().particleBudgetPerTick(), "built-in default matches config.yml");
        assertEquals(4, issues.all().size(), issues.all().toString());
        assertTrue(issues.all().get(0).toString().contains("scheduler.min-interval-minutes"));
    }

    @Test
    void soundsYmlParsesAndEveryVoiceTokenHasASound() throws Exception {
        ConfigIssues issues = new ConfigIssues();
        SoundService sounds = SoundService.load(new ConfigReader(bundled("sounds.yml"), "sounds.yml", issues), null);
        assertTrue(issues.isEmpty(), issues.all().toString());
        for (String token : SimonVoiceLibrary.lines().keySet()) {
            assertNotNull(sounds.cue("voice." + token), token);
            assertNotNull(sounds.cue("voice." + token).packSound(), "voice tokens have resource pack keys");
        }
    }

    @Test
    void everyMessageIsValidMiniMessage() throws Exception {
        YamlConfiguration yaml = bundled("messages.yml");
        MiniMessage mini = MiniMessage.miniMessage();
        for (String key : yaml.getKeys(true)) {
            if (yaml.isConfigurationSection(key)) {
                continue;
            }
            List<String> values = yaml.isList(key) ? yaml.getStringList(key) : List.of(yaml.getString(key, ""));
            for (String value : values) {
                assertNotNull(mini.deserialize(value), key);
            }
        }
    }

    @Test
    void everyGameHasItsCoreMessages() throws Exception {
        YamlConfiguration yaml = bundled("messages.yml");
        for (GameDefinition def : BuiltinGames.definitions()) {
            for (String key : List.of("name", "title", "icon", "tagline", "how-to-play", "overtime-title", "overtime-subtitle")) {
                assertTrue(yaml.contains("games." + def.id() + "." + key), def.id() + " missing " + key);
            }
        }
    }

    @Test
    void messagesFallBackToDefaultsAndReportMissingKeys() throws Exception {
        YamlConfiguration overrides = new YamlConfiguration();
        overrides.set("join.joined", "custom");
        ArcadeSettings.Branding branding = new ArcadeSettings.Branding("ARCADE", "EVENT", "");
        Messages m = new Messages(bundled("messages.yml"), overrides, branding, null);
        assertEquals("custom", m.raw("join.joined"));
        assertTrue(m.raw("leave.left").contains("<game>"));
        assertEquals("nope.missing", m.raw("nope.missing"));
    }
}
