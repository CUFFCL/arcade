package com.cuffcl.arcade.reward;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * One reward slot for one player in one session, with every chance already rolled. The
 * (session, player, slot) triple is the idempotency key.
 *
 * @param place   the player's placement (0 when not relevant)
 * @param arena   the arena the match was played on ("" when not relevant)
 * @param studio  encoded Reward Studio rewards of this slot (see {@code StudioReward#encode})
 */
public record PlannedReward(String sessionId, UUID playerId, String playerName, String gameId, String slot,
                            long currency, long battlePassXp, long tokens, boolean cosmetic, List<String> commands,
                            int place, String arena, List<String> studio) {

    public PlannedReward {
        commands = List.copyOf(commands);
        studio = studio == null ? List.of() : List.copyOf(studio);
        arena = arena == null ? "" : arena;
    }

    public PlannedReward(String sessionId, UUID playerId, String playerName, String gameId, String slot,
                         long currency, long battlePassXp, long tokens, boolean cosmetic, List<String> commands) {
        this(sessionId, playerId, playerName, gameId, slot, currency, battlePassXp, tokens, cosmetic, commands, 0, "", List.of());
    }

    /** One Reward Studio reward earned by one player. */
    public static PlannedReward studio(String sessionId, UUID playerId, String playerName, String gameId, String slot,
                                       int place, String arena, String encodedReward) {
        return new PlannedReward(sessionId, playerId, playerName, gameId, slot, 0, 0, 0, false, List.of(), place, arena,
                List.of(encodedReward));
    }

    public boolean isEmpty() {
        return currency == 0 && battlePassXp == 0 && tokens == 0 && !cosmetic && commands.isEmpty() && studio.isEmpty();
    }

    /** Compact payload stored in the ledger so failed deliveries can be retried exactly. */
    public String encode() {
        StringBuilder sb = new StringBuilder();
        sb.append("c=").append(currency).append(';');
        sb.append("x=").append(battlePassXp).append(';');
        sb.append("t=").append(tokens).append(';');
        sb.append("k=").append(cosmetic ? 1 : 0).append(';');
        sb.append("g=").append(gameId).append(';');
        sb.append("n=").append(playerName);
        for (String command : commands) {
            sb.append(";m=").append(command.replace(";", "\\u003b"));
        }
        if (place > 0) {
            sb.append(";p=").append(place);
        }
        if (!arena.isEmpty()) {
            sb.append(";a=").append(arena);
        }
        for (String s : studio) {
            // URL-safe base64: never contains ';' or '='-splitting problems at the first '='
            sb.append(";s=").append(s);
        }
        return sb.toString();
    }

    public static PlannedReward decode(String sessionId, UUID playerId, String slot, String payload) {
        long currency = 0;
        long xp = 0;
        long tokens = 0;
        boolean cosmetic = false;
        String game = "unknown";
        String name = "";
        int place = 0;
        String arena = "";
        List<String> commands = new ArrayList<>();
        List<String> studio = new ArrayList<>();
        for (String part : payload.split(";")) {
            int eq = part.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            String key = part.substring(0, eq);
            String value = part.substring(eq + 1);
            switch (key) {
                case "c" -> currency = Long.parseLong(value);
                case "x" -> xp = Long.parseLong(value);
                case "t" -> tokens = Long.parseLong(value);
                case "k" -> cosmetic = "1".equals(value);
                case "g" -> game = value;
                case "n" -> name = value;
                case "m" -> commands.add(value.replace("\\u003b", ";"));
                case "p" -> place = Integer.parseInt(value);
                case "a" -> arena = value;
                case "s" -> studio.add(value);
                default -> {
                    // forward compatible: unknown keys are ignored
                }
            }
        }
        return new PlannedReward(sessionId, playerId, name, game, slot, currency, xp, tokens, cosmetic, commands, place,
                arena, studio);
    }
}
