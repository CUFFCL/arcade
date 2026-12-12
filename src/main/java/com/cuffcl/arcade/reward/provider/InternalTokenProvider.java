package com.cuffcl.arcade.reward.provider;

import com.cuffcl.arcade.reward.TokenRewardProvider;
import com.cuffcl.arcade.stats.ProfileService;
import org.bukkit.OfflinePlayer;

/** Event tokens stored in the arcade's own player profiles. */
public final class InternalTokenProvider implements TokenRewardProvider {

    private final ProfileService profiles;

    public InternalTokenProvider(ProfileService profiles) {
        this.profiles = profiles;
    }

    @Override
    public String id() {
        return "internal";
    }

    @Override
    public boolean grantTokens(OfflinePlayer player, long amount) {
        profiles.update(player.getUniqueId(), player.getName(), data -> data.tokens += amount);
        return true;
    }
}
