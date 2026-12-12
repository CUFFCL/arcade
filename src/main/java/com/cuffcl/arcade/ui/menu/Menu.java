package com.cuffcl.arcade.ui.menu;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/**
 * Base of every arcade GUI. Clicks are always cancelled; slots map to handlers. Menus are cheap,
 * short-lived objects created per viewer.
 */
public abstract class Menu implements InventoryHolder {

    /** Click information passed to slot handlers. */
    public record Click(Player player, ClickType type, int slot) {

        public boolean isShift() {
            return type.isShiftClick();
        }
    }

    private final Inventory inventory;
    private final Map<Integer, Consumer<Click>> handlers = new HashMap<>();

    protected Menu(int rows, Component title) {
        this.inventory = Bukkit.createInventory(this, Math.max(1, Math.min(6, rows)) * 9, title);
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    /** Draws (or redraws) the menu contents. */
    protected abstract void render();

    protected void set(int slot, ItemStack item, Consumer<Click> handler) {
        inventory.setItem(slot, item);
        if (handler == null) {
            handlers.remove(slot);
        } else {
            handlers.put(slot, handler);
        }
    }

    protected void set(int slot, ItemStack item) {
        set(slot, item, null);
    }

    protected void clear() {
        inventory.clear();
        handlers.clear();
    }

    protected void fill(ItemStack filler) {
        for (int i = 0; i < inventory.getSize(); i++) {
            if (inventory.getItem(i) == null) {
                inventory.setItem(i, filler);
            }
        }
    }

    public void open(Player player) {
        clear();
        render();
        player.openInventory(inventory);
    }

    public void refresh() {
        clear();
        render();
    }

    /**
     * A click on an item in the viewer's own inventory while this menu is open. The click is always
     * cancelled (nothing moves); return true when the menu used it.
     */
    public boolean onOwnInventoryClick(Player player, ItemStack clicked) {
        return false;
    }

    void handle(Click click) {
        Consumer<Click> handler = handlers.get(click.slot());
        if (handler != null) {
            handler.accept(click);
        }
    }
}
