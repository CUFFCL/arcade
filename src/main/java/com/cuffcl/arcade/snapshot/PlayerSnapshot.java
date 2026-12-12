package com.cuffcl.arcade.snapshot;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.GameMode;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;

/**
 * Everything needed to put a player back exactly as they were on the main world. Item arrays are deep
 * copies taken at capture time; the record itself is treated as immutable.
 */
public record PlayerSnapshot(
        UUID playerId,
        String playerName,
        String sessionId,
        long capturedAtMillis,
        String worldName,
        double x,
        double y,
        double z,
        float yaw,
        float pitch,
        ItemStack[] storage,
        ItemStack[] armor,
        ItemStack offhand,
        int heldSlot,
        float exp,
        int level,
        int totalExperience,
        double health,
        int food,
        float saturation,
        float exhaustion,
        double absorption,
        List<PotionEffect> effects,
        GameMode gameMode,
        boolean allowFlight,
        boolean flying,
        float walkSpeed,
        float flySpeed,
        int fireTicks,
        float fallDistance,
        int remainingAir,
        int freezeTicks,
        boolean glowing,
        boolean collidable,
        Map<String, Map<String, String>> integrationData) {

    public PlayerSnapshot {
        storage = deepCopy(storage);
        armor = deepCopy(armor);
        offhand = offhand == null ? null : offhand.clone();
        effects = List.copyOf(effects);
        integrationData = Map.copyOf(integrationData);
    }

    private static ItemStack[] deepCopy(ItemStack[] items) {
        ItemStack[] copy = new ItemStack[items.length];
        for (int i = 0; i < items.length; i++) {
            copy[i] = items[i] == null ? null : items[i].clone();
        }
        return copy;
    }

    @Override
    public ItemStack[] storage() {
        return deepCopy(storage);
    }

    @Override
    public ItemStack[] armor() {
        return deepCopy(armor);
    }

    @Override
    public ItemStack offhand() {
        return offhand == null ? null : offhand.clone();
    }

    /** Count of non-empty item stacks, used for restoration verification. */
    public int itemStackCount() {
        int count = 0;
        for (ItemStack i : storage) {
            if (!isEmpty(i)) {
                count++;
            }
        }
        for (ItemStack i : armor) {
            if (!isEmpty(i)) {
                count++;
            }
        }
        if (!isEmpty(offhand)) {
            count++;
        }
        return count;
    }

    public static boolean isEmpty(ItemStack item) {
        return item == null || item.getType().isAir() || item.getAmount() <= 0;
    }
}
