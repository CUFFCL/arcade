package com.cuffcl.arcade.reward.provider;

import java.lang.reflect.Method;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.RegisteredServiceProvider;

/**
 * Soft Vault permission hook resolved reflectively: {@code Permission#playerAdd(String, OfflinePlayer, String)}
 * with a null world (global). Works with any permission plugin that registers with Vault.
 */
public final class VaultPermissionProvider {

    private final Object permission;
    private final Method add;
    private final Logger logger;

    private VaultPermissionProvider(Object permission, Method add, Logger logger) {
        this.permission = permission;
        this.add = add;
        this.logger = logger;
    }

    /** A provider when Vault and a permission plugin are present, else {@code null}. */
    public static VaultPermissionProvider tryCreate(Logger logger) {
        if (Bukkit.getPluginManager().getPlugin("Vault") == null) {
            return null;
        }
        try {
            Class<?> type = Class.forName("net.milkbowl.vault.permission.Permission");
            RegisteredServiceProvider<?> rsp = Bukkit.getServicesManager().getRegistration(type);
            if (rsp == null) {
                return null;
            }
            return new VaultPermissionProvider(rsp.getProvider(), type.getMethod("playerAdd", String.class, OfflinePlayer.class,
                    String.class), logger);
        } catch (ReflectiveOperationException | LinkageError ex) {
            logger.log(Level.WARNING, "Vault permissions could not be hooked", ex);
            return null;
        }
    }

    public boolean grant(OfflinePlayer player, String node) {
        try {
            return Boolean.TRUE.equals(add.invoke(permission, null, player, node));
        } catch (ReflectiveOperationException ex) {
            logger.log(Level.SEVERE, "Vault permission grant failed for " + player.getUniqueId(), ex);
            return false;
        }
    }
}
