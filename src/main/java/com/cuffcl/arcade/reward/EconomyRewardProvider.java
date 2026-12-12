package com.cuffcl.arcade.reward;

import org.bukkit.OfflinePlayer;

/** Pays out in-game currency such as ArmorCoins. */
public interface EconomyRewardProvider extends RewardProvider {

    boolean deposit(OfflinePlayer player, long amount);
}
