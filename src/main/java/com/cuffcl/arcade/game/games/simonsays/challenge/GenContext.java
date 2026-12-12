package com.cuffcl.arcade.game.games.simonsays.challenge;

import com.cuffcl.arcade.game.ColorZone;
import java.util.List;
import java.util.Set;

/**
 * Everything the generator considers when building the next command.
 *
 * @param phase              current difficulty phase
 * @param capabilities       arena features available
 * @param colors             colours that have floor zones
 * @param rememberedColor    colour Simon asked players to remember, or null
 * @param rememberedSlot     slot Simon asked players to remember, or 0
 * @param playersSneaking    the previous command left players sneaking
 * @param playersSprinting   the previous command left players sprinting
 * @param travelTicks        time allowance to reach any zone in this arena
 * @param aliveCount         players still in the game
 */
public record GenContext(SimonPhase phase, Set<Capability> capabilities, List<ColorZone> colors,
                         ColorZone rememberedColor, int rememberedSlot, boolean playersSneaking,
                         boolean playersSprinting, int travelTicks, int aliveCount) {

    public GenContext {
        capabilities = Set.copyOf(capabilities);
        colors = List.copyOf(colors);
    }

    public boolean has(Capability capability) {
        return capability == null || capabilities.contains(capability)
                && (capability != Capability.COLOR_ZONES || colors.size() >= 2);
    }
}
