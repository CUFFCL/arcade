package com.cuffcl.arcade.reward.studio;

import java.util.Locale;
import org.bukkit.Material;

/** What a Reward Studio reward gives. */
public enum RewardType {

    /** A copy of an item an admin placed in the editor, with all its data (enchantments, name, model data). */
    ITEM(Material.CHEST, "Item", true, false),
    /** Vanilla experience points. */
    XP(Material.EXPERIENCE_BOTTLE, "Experience", true, false),
    /** Money through the Vault economy. */
    MONEY(Material.GOLD_INGOT, "Money (Vault)", false, false),
    /** A permission node through Vault's permission service (LuckPerms and others). */
    PERMISSION(Material.NAME_TAG, "Permission (Vault)", false, true),
    /** A command run by the console. */
    CONSOLE_COMMAND(Material.COMMAND_BLOCK, "Console command", false, true),
    /** A command run as the player, at home after the match. */
    PLAYER_COMMAND(Material.CHAIN_COMMAND_BLOCK, "Player command", true, true),
    /** A named action handled by another plugin or a Skript script. */
    CUSTOM_ACTION(Material.REPEATING_COMMAND_BLOCK, "Custom action / script hook", false, true);

    private final Material icon;
    private final String label;
    private final boolean needsHome;
    private final boolean trusted;

    RewardType(Material icon, String label, boolean needsHome, boolean trusted) {
        this.icon = icon;
        this.label = label;
        this.needsHome = needsHome;
        this.trusted = trusted;
    }

    public Material icon() {
        return icon;
    }

    public String label() {
        return label;
    }

    /** Delivered only once the player is online and back in their own world (their match inventory is not theirs to keep). */
    public boolean needsHome() {
        return needsHome;
    }

    /** Runs commands or grants permissions: only staff with the commands permission may create or edit it. */
    public boolean trusted() {
        return trusted;
    }

    public static RewardType parse(String raw) {
        try {
            return valueOf(raw.trim().toUpperCase(Locale.ROOT).replace('-', '_'));
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
