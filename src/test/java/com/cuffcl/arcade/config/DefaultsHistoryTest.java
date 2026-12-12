package com.cuffcl.arcade.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.support.ArcadeTestBase;
import com.cuffcl.arcade.support.TestResources;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

/**
 * Servers keep a full copy of each file as first installed. Lines that still hold an earlier
 * version's default must pick up the current default (texts, tuning); lines the server changed
 * must be kept.
 */
class DefaultsHistoryTest extends ArcadeTestBase {

    private static YamlConfiguration history() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().pathSeparator('/');
        try (var in = DefaultsHistoryTest.class.getClassLoader().getResourceAsStream("defaults-history.yml")) {
            assertNotNull(in, "defaults-history.yml is bundled");
            yaml.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        return yaml;
    }

    @Test
    void everyRecordedKeyStillExistsAndDiffersFromTheCurrentDefault() throws Exception {
        YamlConfiguration history = history();
        List<String> problems = new ArrayList<>();
        for (String file : history.getKeys(false)) {
            YamlConfiguration current = TestResources.bundled(file);
            ConfigurationSection section = history.getConfigurationSection(file);
            for (String key : section.getKeys(false)) {
                if (!current.contains(key)) {
                    problems.add(file + ": " + key + " is not a current default");
                    continue;
                }
                String now = String.valueOf(current.get(key) instanceof List<?> l ? String.join("\n", l.stream().map(String::valueOf).toList())
                        : current.get(key));
                for (Object old : section.getList(key)) {
                    String was = old instanceof List<?> l ? String.join("\n", l.stream().map(String::valueOf).toList()) : String.valueOf(old);
                    if (was.equals(now)) {
                        problems.add(file + ": " + key + " lists the current default as old");
                    }
                }
            }
        }
        assertTrue(problems.isEmpty(), String.join("\n", problems));
        assertTrue(history.getConfigurationSection("messages.yml").getKeys(false).contains("setup.step-incomplete"));
    }

    @Test
    void oldDefaultsAreUpgradedAndCustomisedLinesKept() throws Exception {
        YamlConfiguration file = new YamlConfiguration();
        file.set("setup.step-incomplete", "<red>This step is not complete yet.</red>");
        file.set("setup.cancelled", "<gray>My own text.</gray>");
        file.set("games.time_bomb.timer-ok", "<green>custom</green>");
        YamlConfiguration current = TestResources.bundled("messages.yml");
        int upgraded = ConfigManager.upgradeOldDefaults("messages.yml", file, current, history());
        assertEquals(1, upgraded);
        assertEquals(current.getString("setup.step-incomplete"), file.getString("setup.step-incomplete"));
        assertEquals("<gray>My own text.</gray>", file.getString("setup.cancelled"));
        assertEquals("<green>custom</green>", file.getString("games.time_bomb.timer-ok"));
    }

    @Test
    void aServerInstalledWithAnOlderVersionGetsCurrentTextsAndTuning() throws Exception {
        File folder = plugin.getDataFolder();
        YamlConfiguration messages = YamlConfiguration.loadConfiguration(new File(folder, "messages.yml"));
        messages.set("setup.step-incomplete", "<red>This step is not complete yet.</red>");
        messages.set("setup.cancelled", "<gray>Kept as written.</gray>");
        messages.save(new File(folder, "messages.yml"));
        YamlConfiguration games = YamlConfiguration.loadConfiguration(new File(folder, "games.yml"));
        games.set("games.simon_says.tuning.type-chars-per-tick", 2);
        games.save(new File(folder, "games.yml"));
        YamlConfiguration config = YamlConfiguration.loadConfiguration(new File(folder, "config.yml"));
        config.set("effects.particle-budget-per-tick", 300);
        config.save(new File(folder, "config.yml"));

        ConfigManager.Snapshot snapshot = core.config().loadNow();
        assertTrue(snapshot.messages().raw("setup.step-incomplete").contains("Not done yet"),
                snapshot.messages().raw("setup.step-incomplete"));
        assertEquals("<gray>Kept as written.</gray>", snapshot.messages().raw("setup.cancelled"));
        assertEquals(120, snapshot.settings().effects().particleBudgetPerTick());
        String simon = String.valueOf(snapshot.game("simon_says").tuning());
        assertTrue(simon.contains("typeCharsPerTick=3"), simon);
        assertFalse(Files.readString(new File(folder, "messages.yml").toPath()).contains("Not done yet"),
                "the server's file itself is not rewritten");
    }
}
