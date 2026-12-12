package com.cuffcl.arcade.game.games.hotpotato;

import com.cuffcl.arcade.config.ConfigReader;

/** Hot Potato tunables from {@code games.yml -> games.hot_potato.tuning}. */
public record HotPotatoTuning(
        double roundSecondsBase,
        double roundSecondsPerPlayer,
        int roundSecondsMin,
        int roundSecondsMax,
        int playersPerPotato,
        double maxHolderFraction,
        int potatoRampRounds,
        int antiReturnTicks,
        int intermissionTicks,
        int suddenDeathRoundSeconds,
        int suddenDeathAntiReturnTicks,
        int overtimeRoundSeconds,
        int overtimePlayersPerPotato,
        double launchRadius,
        double explosionKnockback) {

    public static HotPotatoTuning defaults() {
        return new HotPotatoTuning(10, 0.1, 8, 16, 5, 0.34, 1, 25, 50, 7, 10, 6, 3, 7.0, 0.6);
    }

    public static HotPotatoTuning load(ConfigReader r) {
        HotPotatoTuning d = defaults();
        int min = r.getInt("round-seconds-min", d.roundSecondsMin(), 3, 60);
        int max = r.getInt("round-seconds-max", d.roundSecondsMax(), min, 120);
        return new HotPotatoTuning(
                r.getDouble("round-seconds-base", d.roundSecondsBase(), 1, 60),
                r.getDouble("round-seconds-per-player", d.roundSecondsPerPlayer(), 0, 2),
                min, max,
                r.getInt("players-per-potato", d.playersPerPotato(), 2, 50),
                r.getDouble("max-holder-fraction", d.maxHolderFraction(), 0.05, 0.5),
                r.getInt("potato-ramp-rounds", d.potatoRampRounds(), 1, 10),
                r.getInt("anti-return-ticks", d.antiReturnTicks(), 0, 100),
                r.getInt("intermission-ticks", d.intermissionTicks(), 10, 200),
                r.getInt("sudden-death-round-seconds", d.suddenDeathRoundSeconds(), 3, 30),
                r.getInt("sudden-death-anti-return-ticks", d.suddenDeathAntiReturnTicks(), 0, 100),
                r.getInt("overtime-round-seconds", d.overtimeRoundSeconds(), 3, 30),
                r.getInt("overtime-players-per-potato", d.overtimePlayersPerPotato(), 2, 50),
                r.getDouble("launch-radius", d.launchRadius(), 0, 30),
                r.getDouble("explosion-knockback", d.explosionKnockback(), 0, 1.5));
    }
}
