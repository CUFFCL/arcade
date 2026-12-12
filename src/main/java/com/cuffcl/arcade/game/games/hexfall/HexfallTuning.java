package com.cuffcl.arcade.game.games.hexfall;

import com.cuffcl.arcade.config.ConfigReader;
import java.util.Locale;
import org.bukkit.Material;

/** Hexfall tunables from {@code games.yml -> games.hexfall.tuning}. */
public record HexfallTuning(int crackDelayStartTicks, int crackDelayMinTicks, int crackDelayRampSeconds,
                            int meltdownCrackDelayTicks, int meltdownRandomCracksPerSecond, Material crackedMaterial,
                            boolean doubleJump, int doubleJumpUses, boolean restorePlatform, int restoreUses,
                            int startGraceTicks) {

    public static HexfallTuning defaults() {
        return new HexfallTuning(12, 5, 120, 3, 6, Material.RED_TERRACOTTA, true, 1, true, 1, 40);
    }

    public static HexfallTuning load(ConfigReader r) {
        HexfallTuning d = defaults();
        String rawMaterial = r.getString("cracked-material", d.crackedMaterial().name());
        Material cracked = Material.matchMaterial(rawMaterial.toUpperCase(Locale.ROOT));
        if (cracked == null || !cracked.isBlock() || cracked.isAir()) {
            r.warn("cracked-material", "'" + rawMaterial + "' is not a solid block, using " + d.crackedMaterial());
            cracked = d.crackedMaterial();
        }
        int start = r.getInt("crack-delay-start-ticks", d.crackDelayStartTicks(), 2, 60);
        return new HexfallTuning(start,
                r.getInt("crack-delay-min-ticks", d.crackDelayMinTicks(), 1, start),
                r.getInt("crack-delay-ramp-seconds", d.crackDelayRampSeconds(), 10, 300),
                r.getInt("meltdown-crack-delay-ticks", d.meltdownCrackDelayTicks(), 1, 30),
                r.getInt("meltdown-random-cracks-per-second", d.meltdownRandomCracksPerSecond(), 0, 100),
                cracked,
                r.getBoolean("double-jump", d.doubleJump()),
                r.getInt("double-jump-uses", d.doubleJumpUses(), 0, 5),
                r.getBoolean("restore-platform", d.restorePlatform()),
                r.getInt("restore-uses", d.restoreUses(), 0, 5),
                r.getInt("start-grace-ticks", d.startGraceTicks(), 0, 200));
    }
}
