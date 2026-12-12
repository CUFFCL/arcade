package com.cuffcl.arcade.reward.studio;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.bukkit.Material;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

/**
 * Turns an item into text and back without losing anything: Paper's binary item format keeps every
 * data component (enchantments, names, lore, custom model data, plugin data). Where that format is not
 * available the Bukkit serialisation is used instead.
 */
public final class ItemCodec {

    private ItemCodec() {
    }

    public static String encode(ItemStack item) {
        ItemStack one = item.clone();
        one.setAmount(1);
        try {
            return "b:" + Base64.getEncoder().encodeToString(one.serializeAsBytes());
        } catch (RuntimeException | LinkageError unsupported) {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.set("item", one);
            return "y:" + Base64.getEncoder().encodeToString(yaml.saveToString().getBytes(StandardCharsets.UTF_8));
        }
    }

    /** The item, or {@code null} when the text is not a valid item. {@code m:DIAMOND} is a plain item, for hand-written files. */
    public static ItemStack decode(String encoded) {
        if (encoded == null || encoded.length() < 3) {
            return null;
        }
        if (encoded.startsWith("m:")) {
            Material m = Material.matchMaterial(encoded.substring(2).trim());
            return m == null || !m.isItem() || m.isAir() ? null : new ItemStack(m);
        }
        try {
            byte[] bytes = Base64.getDecoder().decode(encoded.substring(2));
            if (encoded.startsWith("b:")) {
                return ItemStack.deserializeBytes(bytes);
            }
            if (encoded.startsWith("y:")) {
                YamlConfiguration yaml = new YamlConfiguration();
                yaml.loadFromString(new String(bytes, StandardCharsets.UTF_8));
                return yaml.getItemStack("item");
            }
        } catch (RuntimeException | InvalidConfigurationException | LinkageError ex) {
            return null;
        }
        return null;
    }
}
