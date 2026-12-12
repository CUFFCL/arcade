package com.cuffcl.arcade.config;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Immutable view of {@code rewards.yml}. */
public record RewardSettings(
        String currencyName,
        int minParticipants,
        int smallLobbyThreshold,
        double smallLobbyMultiplier,
        Bundle participation,
        Map<Integer, Bundle> placements,
        Bundle winnerBonus,
        Providers providers,
        Streak streak) {

    /** A set of rewards granted together. Chances are in [0, 1]. */
    public record Bundle(long currency, long battlePassXp, int tokens, double tokenChance, double cosmeticChance) {
        public static final Bundle EMPTY = new Bundle(0, 0, 0, 0, 0);

        public boolean isEmpty() {
            return currency == 0 && battlePassXp == 0 && tokens == 0 && tokenChance == 0 && cosmeticChance == 0;
        }
    }

    public enum CurrencyMode { VAULT, COMMAND, NONE }

    public enum ExternalMode { COMMAND, NONE }

    public enum TokenMode { INTERNAL, COMMAND, NONE }

    public enum AfterMystery { RESET, HOLD }

    public record Providers(CurrencyMode currency, String currencyCommand, ExternalMode battlePass,
                            String battlePassCommand, TokenMode tokens, String tokensCommand,
                            ExternalMode cosmetic, String cosmeticCommand, int maxDeliveryAttempts) { }

    public record Streak(boolean enabled, int expireHours, Map<Integer, Integer> bonusPercent, int mysteryAt,
                         Bundle mysteryReward, List<String> mysteryCommands, AfterMystery afterMystery) {

        /** Bonus percentage applied to battle pass XP for the given (already incremented) streak. */
        public int bonusFor(int streak) {
            int bestTier = Integer.MIN_VALUE;
            int bonus = 0;
            for (Map.Entry<Integer, Integer> e : bonusPercent.entrySet()) {
                if (streak >= e.getKey() && e.getKey() > bestTier) {
                    bestTier = e.getKey();
                    bonus = e.getValue();
                }
            }
            return bonus;
        }
    }

    public Bundle placement(int place) {
        return placements.getOrDefault(place, Bundle.EMPTY);
    }

    public static RewardSettings load(ConfigReader root) {
        Map<Integer, Bundle> placements = new TreeMap<>();
        ConfigReader placementReader = root.child("placements");
        for (String key : placementReader.keys()) {
            try {
                int place = Integer.parseInt(key);
                if (place < 1 || place > 10) {
                    placementReader.warn(key, "placement must be between 1 and 10");
                    continue;
                }
                placements.put(place, bundle(placementReader.child(key)));
            } catch (NumberFormatException ex) {
                placementReader.warn(key, "placement keys must be numbers");
            }
        }
        if (placements.isEmpty() && !root.has("placements")) {
            placements.put(1, new Bundle(1500, 0, 0, 0, 0));
            placements.put(2, new Bundle(900, 0, 0, 0, 0));
            placements.put(3, new Bundle(500, 0, 0, 0, 0));
        }

        ConfigReader p = root.child("providers");
        Providers providers = new Providers(
                p.getEnum("currency", CurrencyMode.class, CurrencyMode.VAULT),
                p.getString("currency-command", "eco give {player} {amount}"),
                p.getEnum("battlepass", ExternalMode.class, ExternalMode.NONE),
                p.getString("battlepass-command", "battlepass give xp {player} {amount}"),
                p.getEnum("tokens", TokenMode.class, TokenMode.INTERNAL),
                p.getString("tokens-command", "tokens give {player} {amount}"),
                p.getEnum("cosmetic", ExternalMode.class, ExternalMode.NONE),
                p.getString("cosmetic-command", "crates key give {player} event 1"),
                p.getInt("max-delivery-attempts", 3, 1, 10));

        ConfigReader s = root.child("streak");
        Map<Integer, Integer> bonus = new TreeMap<>();
        ConfigReader tiers = s.child("bonus-percent");
        for (String key : tiers.keys()) {
            try {
                bonus.put(Integer.parseInt(key), tiers.getInt(key, 0, 0, 500));
            } catch (NumberFormatException ex) {
                tiers.warn(key, "streak tier keys must be numbers");
            }
        }
        if (bonus.isEmpty() && !s.has("bonus-percent")) {
            bonus.put(1, 5);
            bonus.put(2, 10);
            bonus.put(3, 15);
        }
        Streak streak = new Streak(
                s.getBoolean("enabled", true),
                s.getInt("expire-hours", 24, 1, 24 * 30),
                bonus,
                s.getInt("mystery-at", 4, 0, 100),
                bundle(s.child("mystery-reward")),
                s.getStringList("mystery-commands", List.of()),
                s.getEnum("after-mystery", AfterMystery.class, AfterMystery.RESET));

        return new RewardSettings(
                root.getString("currency-name", "ArmorCoins"),
                root.getInt("min-participants", 2, 1, 1000),
                root.getInt("small-lobby-threshold", 5, 0, 1000),
                root.getDouble("small-lobby-multiplier", 0.5, 0.0, 1.0),
                bundle(root.child("participation")),
                Map.copyOf(placements),
                bundle(root.child("winner-bonus")),
                providers,
                streak);
    }

    private static Bundle bundle(ConfigReader r) {
        return new Bundle(
                r.getInt("currency", 0, 0, 1_000_000_000),
                r.getInt("battlepass-xp", 0, 0, 1_000_000_000),
                r.getInt("tokens", 0, 0, 1_000_000),
                r.getDouble("token-chance", 0, 0, 1),
                r.getDouble("cosmetic-chance", 0, 0, 1));
    }
}
