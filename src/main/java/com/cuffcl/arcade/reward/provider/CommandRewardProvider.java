package com.cuffcl.arcade.reward.provider;

import com.cuffcl.arcade.reward.BattlePassRewardProvider;
import com.cuffcl.arcade.reward.CosmeticRewardProvider;
import com.cuffcl.arcade.reward.EconomyRewardProvider;
import com.cuffcl.arcade.reward.TokenRewardProvider;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;

/**
 * Generic provider that runs a console command template. Works with any economy, battle pass or
 * crate plugin without a compile-time dependency. Placeholders: {player}, {uuid}, {amount}, {game}.
 */
public final class CommandRewardProvider
        implements EconomyRewardProvider, BattlePassRewardProvider, TokenRewardProvider, CosmeticRewardProvider {

    private final String id;
    private final String template;
    private final Logger logger;

    public CommandRewardProvider(String id, String template, Logger logger) {
        this.id = id;
        this.template = template;
        this.logger = logger;
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public boolean isAvailable() {
        return !template.isBlank();
    }

    private boolean run(OfflinePlayer player, long amount, String game) {
        String name = player.getName();
        if (name == null || !name.matches("[A-Za-z0-9_.*\\-]{1,32}")) {
            logger.warning("Reward command skipped: unsafe or unknown player name for " + player.getUniqueId());
            return false;
        }
        String command = template.replace("{player}", name)
                .replace("{uuid}", player.getUniqueId().toString())
                .replace("{amount}", Long.toString(amount))
                .replace("{game}", game == null ? "" : game);
        if (command.startsWith("/")) {
            command = command.substring(1);
        }
        boolean ok = Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
        if (!ok) {
            logger.warning("Reward command '" + command + "' (" + id + ") was not handled by any plugin");
        }
        return ok;
    }

    @Override
    public boolean deposit(OfflinePlayer player, long amount) {
        return run(player, amount, null);
    }

    @Override
    public boolean grantXp(OfflinePlayer player, long amount) {
        return run(player, amount, null);
    }

    @Override
    public boolean grantTokens(OfflinePlayer player, long amount) {
        return run(player, amount, null);
    }

    @Override
    public boolean grantCosmetic(OfflinePlayer player, String sourceGameId) {
        return run(player, 1, sourceGameId);
    }
}
