package com.cuffcl.arcade.reward;

import org.bukkit.OfflinePlayer;

/** Grants event tokens. */
public interface TokenRewardProvider extends RewardProvider {

    boolean grantTokens(OfflinePlayer player, long amount);
}
