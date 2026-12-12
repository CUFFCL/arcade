package com.cuffcl.arcade.arena;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

/** Hand-edited arenas.yml entries with ids that could name files outside the journal folder are skipped. */
class ArenaIdHardeningTest {

    @Test
    void unsafeArenaIdsAreRejectedOnLoad() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("x.game", "hot_potato");
        yaml.set("x.world", "arcade");
        for (String bad : new String[] {"../evil", "a/b", "UPPER", "x", "has space", "dot.dot"}) {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> ArenaManager.parse(bad, yaml.getConfigurationSection("x")), bad);
            assertTrue(ex.getMessage().contains("a-z"), ex.getMessage());
        }
    }
}
