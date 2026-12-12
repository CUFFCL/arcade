package com.cuffcl.arcade.reward;

import org.bukkit.OfflinePlayer;

/** Grants a cosmetic reward (crate key, unlock roll) after a successful chance roll. */
public interface CosmeticRewardProvider extends RewardProvider {

    boolean grantCosmetic(OfflinePlayer player, String sourceGameId);
}
