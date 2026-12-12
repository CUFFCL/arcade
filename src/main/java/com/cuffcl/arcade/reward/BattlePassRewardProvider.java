package com.cuffcl.arcade.reward;

import org.bukkit.OfflinePlayer;

/** Grants battle pass experience. */
public interface BattlePassRewardProvider extends RewardProvider {

    boolean grantXp(OfflinePlayer player, long amount);
}
