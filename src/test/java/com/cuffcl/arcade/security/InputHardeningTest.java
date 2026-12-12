package com.cuffcl.arcade.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.config.ArcadeSettings;
import com.cuffcl.arcade.config.ConfigIssues;
import com.cuffcl.arcade.config.ConfigReader;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

/** Values from configs, arenas.yml and player names never reach file paths or commands unchecked. */
class InputHardeningTest {

    private static ArcadeSettings settingsWithSqliteFile(String file, ConfigIssues issues) {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("storage.sqlite-file", file);
        return ArcadeSettings.load(new ConfigReader(yaml, "config.yml", issues));
    }

    @Test
    void sqliteFileCannotEscapeThePluginFolder() {
        for (String bad : new String[] {"../arcade.db", "..\\arcade.db", "/etc/arcade.db", "C:/x.db", "a/../../b.db", ".."}) {
            ConfigIssues issues = new ConfigIssues();
            assertEquals("arcade.db", settingsWithSqliteFile(bad, issues).storage().sqliteFile(), bad);
            assertFalse(issues.isEmpty(), "a warning explains the fallback for " + bad);
        }
        ConfigIssues issues = new ConfigIssues();
        assertEquals("events-2026.db", settingsWithSqliteFile("events-2026.db", issues).storage().sqliteFile());
        assertTrue(issues.isEmpty());
    }
}
