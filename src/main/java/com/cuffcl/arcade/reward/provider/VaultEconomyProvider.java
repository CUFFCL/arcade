package com.cuffcl.arcade.reward.provider;

import com.cuffcl.arcade.reward.EconomyRewardProvider;
import java.lang.reflect.Method;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.RegisteredServiceProvider;

/**
 * Soft Vault integration resolved reflectively, so the arcade has no hard dependency on Vault.
 * Uses {@code Economy#depositPlayer(OfflinePlayer, double)} and checks the transaction result.
 */
public final class VaultEconomyProvider implements EconomyRewardProvider {

    private final Object economy;
    private final Method deposit;
    private final Method success;
    private final Logger logger;

    private VaultEconomyProvider(Object economy, Method deposit, Method success, Logger logger) {
        this.economy = economy;
        this.deposit = deposit;
        this.success = success;
        this.logger = logger;
    }

    /** Returns a provider when Vault and an economy implementation are present, else {@code null}. */
    public static VaultEconomyProvider tryCreate(Logger logger) {
        if (Bukkit.getPluginManager().getPlugin("Vault") == null) {
            return null;
        }
        try {
            Class<?> economyClass = Class.forName("net.milkbowl.vault.economy.Economy");
            RegisteredServiceProvider<?> rsp = Bukkit.getServicesManager().getRegistration(economyClass);
            if (rsp == null) {
                logger.warning("Vault is installed but no economy plugin is registered with it");
                return null;
            }
            Object economy = rsp.getProvider();
            Method deposit = economyClass.getMethod("depositPlayer", OfflinePlayer.class, double.class);
            Class<?> response = Class.forName("net.milkbowl.vault.economy.EconomyResponse");
            Method success = response.getMethod("transactionSuccess");
            return new VaultEconomyProvider(economy, deposit, success, logger);
        } catch (ReflectiveOperationException | LinkageError ex) {
            logger.log(Level.WARNING, "Vault economy could not be hooked", ex);
            return null;
        }
    }

    @Override
    public String id() {
        return "vault";
    }

    @Override
    public boolean deposit(OfflinePlayer player, long amount) {
        try {
            Object response = deposit.invoke(economy, player, (double) amount);
            return Boolean.TRUE.equals(success.invoke(response));
        } catch (ReflectiveOperationException ex) {
            logger.log(Level.SEVERE, "Vault deposit failed for " + player.getUniqueId(), ex);
            return false;
        }
    }
}
