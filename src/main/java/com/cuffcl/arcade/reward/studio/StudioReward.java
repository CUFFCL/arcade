package com.cuffcl.arcade.reward.studio;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * One reward configured in the Reward Studio.
 *
 * @param id       short stable id, unique within its game
 * @param type     what it gives
 * @param label    name shown to staff and in the player's reward list
 * @param enabled  disabled rewards are kept but never paid
 * @param amount   item count, XP points, money amount; 1 for commands and actions
 * @param chance   probability from 0.01 to 1 that a qualifying player gets it
 * @param data     the item (encoded), the command template, the permission node or the action id
 * @param params   parameters for a custom action ({@code key -> value})
 */
public record StudioReward(String id, RewardType type, String label, boolean enabled, long amount, double chance,
                           String data, Map<String, String> params) {

    private static final Pattern ID = Pattern.compile("[a-z0-9]{2,16}");
    private static final Pattern NODE = Pattern.compile("[A-Za-z0-9_.\\-*]{1,128}");
    private static final Pattern ACTION = Pattern.compile("[a-z0-9_\\-]{1,48}");
    private static final Pattern PARAM = Pattern.compile("[A-Za-z0-9_.:\\-]{1,64}");

    public StudioReward {
        label = label == null ? "" : label;
        data = data == null ? "" : data;
        params = params == null ? Map.of() : Map.copyOf(new LinkedHashMap<>(params));
    }

    public StudioReward withEnabled(boolean value) {
        return new StudioReward(id, type, label, value, amount, chance, data, params);
    }

    public StudioReward withAmount(long value) {
        return new StudioReward(id, type, label, enabled, value, chance, data, params);
    }

    public StudioReward withChance(double value) {
        return new StudioReward(id, type, label, enabled, amount, value, data, params);
    }

    public StudioReward withData(String value) {
        return new StudioReward(id, type, label, enabled, amount, chance, value, params);
    }

    public StudioReward withLabel(String value) {
        return new StudioReward(id, type, value, enabled, amount, chance, data, params);
    }

    public StudioReward withParams(Map<String, String> value) {
        return new StudioReward(id, type, label, enabled, amount, chance, data, value);
    }

    public StudioReward withId(String value) {
        return new StudioReward(value, type, label, enabled, amount, chance, data, params);
    }

    /** Everything wrong with this reward, in words for staff; empty when it can be saved. */
    public List<String> problems() {
        List<String> out = new ArrayList<>();
        if (id == null || !ID.matcher(id).matches()) {
            out.add("Invalid id");
        }
        if (type == null) {
            out.add("No reward type");
            return out;
        }
        if (chance <= 0 || chance > 1) {
            out.add("The chance must be above 0% and at most 100%");
        }
        long max = switch (type) {
            case ITEM -> 64L * 36;
            case XP -> 1_000_000L;
            case MONEY -> 1_000_000_000L;
            default -> 1;
        };
        if (amount < 1 || amount > max) {
            out.add("The amount must be from 1 to " + max);
        }
        switch (type) {
            case ITEM -> {
                if (data.isEmpty()) {
                    out.add("No item chosen yet: click an item in your inventory");
                }
            }
            case PERMISSION -> {
                if (!NODE.matcher(data).matches()) {
                    out.add("A permission node uses letters, digits and . _ - * only");
                }
            }
            case CONSOLE_COMMAND, PLAYER_COMMAND -> out.addAll(Placeholders.problems(data));
            case CUSTOM_ACTION -> {
                if (!ACTION.matcher(data).matches()) {
                    out.add("An action id uses a-z, 0-9, _ and - only");
                }
                for (Map.Entry<String, String> e : params.entrySet()) {
                    if (!PARAM.matcher(e.getKey()).matches() || !PARAM.matcher(e.getValue()).matches()) {
                        out.add("Parameter " + e.getKey() + " uses characters a script cannot take safely");
                    }
                }
                if (params.size() > 8) {
                    out.add("At most 8 parameters");
                }
            }
            default -> {
                // XP and MONEY need only the amount
            }
        }
        if (label.length() > 48) {
            out.add("The name is longer than 48 characters");
        }
        return out;
    }

    public boolean valid() {
        return problems().isEmpty();
    }

    /** One line for the reward ledger: the exact reward a player earned, even if it is edited later. */
    public String encode() {
        StringBuilder p = new StringBuilder();
        params.forEach((k, v) -> p.append(k).append('=').append(v).append('&'));
        String raw = String.join("\u001f", "1", id, type.name(), Long.toString(amount), Double.toString(chance),
                b64(label), b64(data), b64(p.toString()));
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    public static StudioReward decode(String encoded) {
        String raw = new String(Base64.getUrlDecoder().decode(encoded), StandardCharsets.UTF_8);
        String[] f = raw.split("\u001f", -1);
        if (f.length < 8 || !f[0].equals("1")) {
            throw new IllegalArgumentException("Unknown reward format");
        }
        Map<String, String> params = new LinkedHashMap<>();
        for (String kv : unb64(f[7]).split("&")) {
            int eq = kv.indexOf('=');
            if (eq > 0) {
                params.put(kv.substring(0, eq), kv.substring(eq + 1));
            }
        }
        return new StudioReward(f[1], RewardType.parse(f[2]), unb64(f[5]), true, Long.parseLong(f[3]),
                Double.parseDouble(f[4]), unb64(f[6]), params);
    }

    private static String b64(String s) {
        return Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8));
    }

    private static String unb64(String s) {
        return new String(Base64.getDecoder().decode(s), StandardCharsets.UTF_8);
    }
}
