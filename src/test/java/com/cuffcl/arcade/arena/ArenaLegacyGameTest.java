package com.cuffcl.arcade.arena;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

/** Arenas saved for BlastBall are Balley arenas; arenas of the removed Sky Sweep still load, under their old game. */
class ArenaLegacyGameTest {

    private static Arena read(String game) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString("""
                arena:
                  game: %s
                  world: arcade
                  enabled: true
                  center: 0.5,101.0,0.5,0.0,0.0
                  bounds: -14,96,-14,14,118,14
                  spectator: 0.5,110.0,-15.5,0.0,0.0
                """.formatted(game));
        return ArenaManager.parse("old_arena", yaml.getConfigurationSection("arena"));
    }

    @Test
    void aBlastBallArenaIsABalleyArena() throws Exception {
        assertEquals("balley", read("blast_ball").gameId());
        assertEquals("old_arena", read("blast_ball").id(), "the arena keeps its id");
    }

    @Test
    void aSkySweepArenaIsKeptAsItWas() throws Exception {
        assertEquals("sky_sweep", read("sky_sweep").gameId());
    }
}
