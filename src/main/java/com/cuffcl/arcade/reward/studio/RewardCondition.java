package com.cuffcl.arcade.reward.studio;

import java.util.List;
import java.util.Locale;
import org.bukkit.Material;

/**
 * When a Reward Studio reward is earned. Stored as a short key: {@code participation}, {@code win},
 * {@code place:2}, {@code top:3} or {@code wins:5} (the player's 5th win of this game; of any game for
 * the global defaults).
 */
public record RewardCondition(Kind kind, int n) {

    /** Condition kinds. */
    public enum Kind { PARTICIPATION, WIN, PLACE, TOP, WINS }

    /** The conditions offered in the editor, in display order. */
    public static final List<RewardCondition> MENU = List.of(new RewardCondition(Kind.PARTICIPATION, 0),
            new RewardCondition(Kind.WIN, 0), new RewardCondition(Kind.PLACE, 2), new RewardCondition(Kind.PLACE, 3),
            new RewardCondition(Kind.TOP, 3), new RewardCondition(Kind.TOP, 5), new RewardCondition(Kind.WINS, 3),
            new RewardCondition(Kind.WINS, 10), new RewardCondition(Kind.WINS, 25));

    public RewardCondition {
        if ((kind == Kind.PLACE || kind == Kind.TOP || kind == Kind.WINS) && (n < 1 || n > 1000)) {
            throw new IllegalArgumentException("Condition " + kind + " needs a number from 1 to 1000");
        }
        if (kind == Kind.PARTICIPATION || kind == Kind.WIN) {
            n = 0;
        }
    }

    public static RewardCondition parse(String key) {
        if (key == null) {
            return null;
        }
        String k = key.trim().toLowerCase(Locale.ROOT);
        try {
            if (k.equals("participation")) {
                return new RewardCondition(Kind.PARTICIPATION, 0);
            }
            if (k.equals("win")) {
                return new RewardCondition(Kind.WIN, 0);
            }
            int colon = k.indexOf(':');
            if (colon > 0) {
                int n = Integer.parseInt(k.substring(colon + 1));
                return switch (k.substring(0, colon)) {
                    case "place" -> new RewardCondition(Kind.PLACE, n);
                    case "top" -> new RewardCondition(Kind.TOP, n);
                    case "wins" -> new RewardCondition(Kind.WINS, n);
                    default -> null;
                };
            }
        } catch (RuntimeException ex) {
            return null;
        }
        return null;
    }

    public String key() {
        return switch (kind) {
            case PARTICIPATION -> "participation";
            case WIN -> "win";
            case PLACE -> "place:" + n;
            case TOP -> "top:" + n;
            case WINS -> "wins:" + n;
        };
    }

    public String label() {
        return switch (kind) {
            case PARTICIPATION -> "Taking part";
            case WIN -> "Winning";
            case PLACE -> ordinal(n) + " place";
            case TOP -> "Top " + n;
            case WINS -> ordinal(n) + " win (milestone)";
        };
    }

    public String explanation() {
        return switch (kind) {
            case PARTICIPATION -> "Everyone who finishes the match";
            case WIN -> "The winner";
            case PLACE -> "Exactly " + ordinal(n) + " place";
            case TOP -> "Places 1 to " + n;
            case WINS -> "Once, when a player wins for the " + ordinal(n) + " time";
        };
    }

    public Material icon() {
        return switch (kind) {
            case PARTICIPATION -> Material.OAK_SIGN;
            case WIN -> Material.GOLD_BLOCK;
            case PLACE -> n == 2 ? Material.IRON_BLOCK : Material.COPPER_BLOCK;
            case TOP -> Material.EMERALD;
            case WINS -> Material.NETHER_STAR;
        };
    }

    /**
     * Whether a finisher earns this.
     *
     * @param place      1 for the winner
     * @param winsAfter  the player's win count after this match, or -1 when it is not known (offline)
     */
    public boolean matches(int place, int winsAfter) {
        return switch (kind) {
            case PARTICIPATION -> true;
            case WIN -> place == 1;
            case PLACE -> place == n;
            case TOP -> place <= n;
            case WINS -> place == 1 && winsAfter == n;
        };
    }

    static String ordinal(int n) {
        int mod100 = n % 100;
        String suffix = mod100 >= 11 && mod100 <= 13 ? "th" : switch (n % 10) {
            case 1 -> "st";
            case 2 -> "nd";
            case 3 -> "rd";
            default -> "th";
        };
        return n + suffix;
    }
}
