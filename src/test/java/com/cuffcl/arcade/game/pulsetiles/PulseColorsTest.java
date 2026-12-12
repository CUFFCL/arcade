package com.cuffcl.arcade.game.pulsetiles;

import com.cuffcl.arcade.game.ColorZone;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import org.bukkit.Color;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pulse Tiles uses all eight colours, each on its own block, none two that are hard to tell apart. */
class PulseColorsTest {

    @Test
    void eightColoursEightDistinctBlocks() {
        assertEquals(EnumSet.allOf(ColorZone.class).size(), 8);
        Set<Material> solids = new HashSet<>();
        Set<Material> glass = new HashSet<>();
        for (ColorZone c : ColorZone.values()) {
            assertTrue(solids.add(c.solid()), "own block: " + c);
            assertTrue(glass.add(c.glass()), "own glass: " + c);
        }
        // purple and cyan concrete read as blue next to blue concrete: magenta and light blue instead
        assertEquals(Material.MAGENTA_CONCRETE, ColorZone.PURPLE.solid());
        assertEquals(Material.LIGHT_BLUE_CONCRETE, ColorZone.CYAN.solid());
        assertNotEquals(ColorZone.BLUE.solid(), ColorZone.CYAN.solid());
    }

    @Test
    void theColoursAreFarApart() {
        ColorZone[] all = ColorZone.values();
        for (int i = 0; i < all.length; i++) {
            for (int j = i + 1; j < all.length; j++) {
                Color a = all[i].color();
                Color b = all[j].color();
                double d = Math.sqrt(Math.pow(a.getRed() - b.getRed(), 2) + Math.pow(a.getGreen() - b.getGreen(), 2)
                        + Math.pow(a.getBlue() - b.getBlue(), 2));
                assertTrue(d > 90, all[i] + " vs " + all[j] + ": " + d);
            }
        }
    }

    @Test
    void theBundledMapUsesAllEight() throws Exception {
        String setup = Files.readString(Path.of("maps", "pulse_tiles", "setup.yml"));
        for (ColorZone c : ColorZone.values()) {
            assertTrue(setup.contains(c.tileKey() + ":"), "Prism Lab 03 has " + c + " tiles");
        }
    }
}
