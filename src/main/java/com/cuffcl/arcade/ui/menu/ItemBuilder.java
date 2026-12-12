package com.cuffcl.arcade.ui.menu;

import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;

/** Fluent helper for menu and game items with Adventure names and lore. */
public final class ItemBuilder {

    private final ItemStack item;
    private Component name;
    private final List<Component> lore = new ArrayList<>();
    private boolean glow;

    private ItemBuilder(Material material, int amount) {
        this.item = new ItemStack(material, Math.max(1, Math.min(99, amount)));
    }

    public static ItemBuilder of(Material material) {
        return new ItemBuilder(material, 1);
    }

    public static ItemBuilder of(Material material, int amount) {
        return new ItemBuilder(material, amount);
    }

    public ItemBuilder name(Component name) {
        this.name = name.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
        return this;
    }

    public ItemBuilder lore(Component line) {
        lore.add(line.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE));
        return this;
    }

    public ItemBuilder lore(List<Component> lines) {
        for (Component line : lines) {
            lore(line);
        }
        return this;
    }

    public ItemBuilder glow(boolean value) {
        this.glow = value;
        return this;
    }

    public ItemStack build() {
        item.editMeta(meta -> {
            if (name != null) {
                meta.displayName(name);
            }
            if (!lore.isEmpty()) {
                meta.lore(lore);
            }
            if (glow) {
                meta.setEnchantmentGlintOverride(true);
            }
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        });
        return item;
    }
}
