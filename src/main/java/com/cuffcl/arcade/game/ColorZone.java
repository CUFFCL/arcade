package com.cuffcl.arcade.game;

import com.cuffcl.arcade.arena.ArenaDraft;
import com.cuffcl.arcade.arena.ArenaFeature;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.Material;

/**
 * Colours used by colour-zone games. Every colour also has a name and a unique symbol so the game
 * never relies on colour vision alone. The eight blocks are chosen to be far apart: red, blue, lime,
 * yellow, magenta (PURPLE), orange, light blue (CYAN) and white concrete.
 */
public enum ColorZone {
    RED("RED", "◆", NamedTextColor.RED, Color.fromRGB(215, 30, 40), Material.RED_CONCRETE, Material.RED_STAINED_GLASS),
    BLUE("BLUE", "●", NamedTextColor.BLUE, Color.fromRGB(50, 90, 235), Material.BLUE_CONCRETE, Material.BLUE_STAINED_GLASS),
    GREEN("GREEN", "▲", NamedTextColor.GREEN, Color.fromRGB(60, 200, 70), Material.LIME_CONCRETE, Material.LIME_STAINED_GLASS),
    YELLOW("YELLOW", "★", NamedTextColor.YELLOW, Color.fromRGB(250, 225, 40), Material.YELLOW_CONCRETE, Material.YELLOW_STAINED_GLASS),
    // magenta, not purple concrete: purple concrete is too close to blue concrete to tell apart at a glance
    PURPLE("PURPLE", "✦", NamedTextColor.LIGHT_PURPLE, Color.fromRGB(200, 60, 200), Material.MAGENTA_CONCRETE, Material.MAGENTA_STAINED_GLASS),
    ORANGE("ORANGE", "■", NamedTextColor.GOLD, Color.fromRGB(250, 130, 20), Material.ORANGE_CONCRETE, Material.ORANGE_STAINED_GLASS),
    // light blue, not cyan concrete: cyan concrete is a dark teal that reads as blue next to blue tiles
    CYAN("CYAN", "✚", NamedTextColor.AQUA, Color.fromRGB(60, 200, 240), Material.LIGHT_BLUE_CONCRETE, Material.LIGHT_BLUE_STAINED_GLASS),
    WHITE("WHITE", "❖", NamedTextColor.WHITE, Color.fromRGB(240, 240, 240), Material.WHITE_CONCRETE, Material.WHITE_STAINED_GLASS);

    private final String label;
    private final String symbol;
    private final NamedTextColor text;
    private final Color color;
    private final Material solid;
    private final Material glass;

    ColorZone(String label, String symbol, NamedTextColor text, Color color, Material solid, Material glass) {
        this.label = label;
        this.symbol = symbol;
        this.text = text;
        this.color = color;
        this.solid = solid;
        this.glass = glass;
    }

    public String label() {
        return label;
    }

    public String symbol() {
        return symbol;
    }

    public TextColor textColor() {
        return text;
    }

    public Color color() {
        return color;
    }

    public Material solid() {
        return solid;
    }

    public Material glass() {
        return glass;
    }

    /** Arena region key for this colour's tiles, e.g. {@code tile_red}. */
    public String tileKey() {
        return "tile_" + name().toLowerCase(Locale.ROOT);
    }

    /** Coloured, bold "◆ RED" component. */
    public Component display() {
        return Component.text(symbol + " " + label, text).decorate(TextDecoration.BOLD);
    }

    /** Setup features for colour tile regions (all optional individually; {@code note} explains the total). */
    public static List<ArenaFeature> tileFeatures(int firstN, String note) {
        List<ArenaFeature> out = new ArrayList<>();
        ColorZone[] all = values();
        for (int i = 0; i < Math.min(firstN, all.length); i++) {
            ColorZone c = all[i];
            out.add(ArenaFeature.regions(c.tileKey(), 0, 32, c.label + " tiles",
                    "Select each " + c.label.toLowerCase(Locale.ROOT) + " floor area with the wand and save it. " + note));
        }
        return out;
    }

    /** Validation: at least {@code min} colours must have at least one region. */
    public static List<String> requireColors(ArenaDraft draft, int min) {
        int count = 0;
        for (ColorZone c : values()) {
            if (!draft.allRegions().getOrDefault(c.tileKey(), List.of()).isEmpty()) {
                count++;
            }
        }
        return count >= min ? List.of()
                : List.of("at least " + min + " colours need tile regions (found " + count + ")");
    }
}
