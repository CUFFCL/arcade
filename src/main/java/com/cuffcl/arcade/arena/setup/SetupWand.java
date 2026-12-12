package com.cuffcl.arcade.arena.setup;

import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.ui.menu.ItemBuilder;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/** The staff setup wand item, identified by a persistent data tag. */
public final class SetupWand {

    /** Player inventory slots: 0-8 hotbar, 9-35 storage, 40 off hand. */
    static final int HOTBAR = 9;
    static final int STORAGE_END = 36;
    static final int OFF_HAND = 40;

    /** Where {@link #place} left the wand. */
    public enum Status { IN_HOTBAR, GIVEN, MOVED_TO_HOTBAR, GIVEN_TO_INVENTORY, IN_INVENTORY, NO_ROOM }

    /** Outcome of {@link #place}; {@code slot} is the player inventory slot, or -1. */
    public record Placement(Status status, int slot) {
    }

    private final NamespacedKey key;

    public SetupWand(Plugin plugin) {
        this.key = new NamespacedKey(plugin, "setup_wand");
    }

    public ItemStack create(Messages messages) {
        ItemStack item = ItemBuilder.of(Material.BLAZE_ROD)
                .name(messages.get("setup.wand-item.name"))
                .lore(messages.lines("setup.wand-item.lore"))
                .glow(true)
                .build();
        item.editMeta(meta -> meta.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1));
        return item;
    }

    public boolean isWand(ItemStack item) {
        return item != null && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.BYTE);
    }

    /**
     * Makes sure the player has a wand they can click with: an existing wand is moved into an
     * empty hotbar slot, a new one goes into the held slot when it is empty, else the first empty
     * hotbar slot (which is selected), else the first empty inventory slot. Items are never moved
     * out of the way or overwritten; with no empty slot the result is {@link Status#NO_ROOM}.
     */
    public Placement place(Player player, Messages messages) {
        PlayerInventory inv = player.getInventory();
        int existing = find(inv);
        if (existing >= 0 && existing < HOTBAR) {
            return new Placement(Status.IN_HOTBAR, existing);
        }
        int free = freeHotbarSlot(inv);
        if (existing >= 0) {
            if (free < 0) {
                return new Placement(Status.IN_INVENTORY, existing);
            }
            inv.setItem(free, inv.getItem(existing));
            inv.setItem(existing, null);
            inv.setHeldItemSlot(free);
            return new Placement(Status.MOVED_TO_HOTBAR, free);
        }
        if (free >= 0) {
            inv.setItem(free, create(messages));
            inv.setHeldItemSlot(free);
            return new Placement(Status.GIVEN, free);
        }
        for (int slot = HOTBAR; slot < STORAGE_END; slot++) {
            if (empty(inv.getItem(slot))) {
                inv.setItem(slot, create(messages));
                return new Placement(Status.GIVEN_TO_INVENTORY, slot);
            }
        }
        return new Placement(Status.NO_ROOM, -1);
    }

    /** Removes every wand the player carries (inventory, off hand, cursor, crafting grid). */
    public int removeFrom(Player player) {
        int removed = 0;
        PlayerInventory inv = player.getInventory();
        for (int slot = 0; slot < inv.getSize(); slot++) {
            if (isWand(inv.getItem(slot))) {
                inv.setItem(slot, null);
                removed++;
            }
        }
        if (isWand(player.getItemOnCursor())) {
            player.setItemOnCursor(null);
            removed++;
        }
        Inventory top = player.getOpenInventory().getTopInventory();
        if (top != null && top.getType() == InventoryType.CRAFTING) {
            for (int slot = 0; slot < top.getSize(); slot++) {
                if (isWand(top.getItem(slot))) {
                    top.setItem(slot, null);
                    removed++;
                }
            }
        }
        return removed;
    }

    private int find(PlayerInventory inv) {
        for (int slot = 0; slot < STORAGE_END; slot++) {
            if (isWand(inv.getItem(slot))) {
                return slot;
            }
        }
        return isWand(inv.getItem(OFF_HAND)) ? OFF_HAND : -1;
    }

    private static int freeHotbarSlot(PlayerInventory inv) {
        if (empty(inv.getItem(inv.getHeldItemSlot()))) {
            return inv.getHeldItemSlot();
        }
        for (int slot = 0; slot < HOTBAR; slot++) {
            if (empty(inv.getItem(slot))) {
                return slot;
            }
        }
        return -1;
    }

    private static boolean empty(ItemStack item) {
        return item == null || item.getType().isAir() || item.getAmount() <= 0;
    }
}
