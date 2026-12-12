package com.cuffcl.arcade.reward.studio;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The only placeholders allowed in reward commands, and their safe values. Values come from the
 * plugin (never from player chat) and are checked against a strict character set before they are
 * put into a command; anything else in braces is refused when the reward is saved.
 */
public final class Placeholders {

    public static final List<String> ALLOWED = List.of("player", "uuid", "game", "match", "place", "arena");
    private static final Pattern TOKEN = Pattern.compile("\\{([a-zA-Z_]+)}");
    private static final Pattern SAFE_NAME = Pattern.compile("[A-Za-z0-9_.*-]{1,32}");
    private static final Pattern SAFE_ID = Pattern.compile("[a-z0-9_\\-]{1,64}");
    private static final Pattern SAFE_MATCH = Pattern.compile("[A-Za-z0-9\\-]{1,64}");

    private Placeholders() {
    }

    /** Values for one delivery. */
    public record Values(String player, UUID uuid, String game, String match, int place, String arena) {

        Map<String, String> asMap() {
            Map<String, String> m = new LinkedHashMap<>();
            m.put("player", player);
            m.put("uuid", uuid.toString());
            m.put("game", game);
            m.put("match", match);
            m.put("place", Integer.toString(place));
            m.put("arena", arena == null || arena.isEmpty() ? "none" : arena);
            return m;
        }
    }

    /** Problems with a template, or an empty list. */
    public static List<String> problems(String template) {
        ArrayList<String> out = new ArrayList<>();
        if (template == null || template.isBlank()) {
            out.add("The command is empty");
            return out;
        }
        if (template.length() > 256) {
            out.add("The command is longer than 256 characters");
        }
        if (template.indexOf('\n') >= 0 || template.indexOf('\r') >= 0) {
            out.add("The command has a line break");
        }
        Matcher m = TOKEN.matcher(template);
        while (m.find()) {
            if (!ALLOWED.contains(m.group(1))) {
                out.add("Unknown placeholder {" + m.group(1) + "}; allowed: " + String.join(", ", ALLOWED.stream().map(a -> "{" + a + "}").toList()));
            }
        }
        if (template.startsWith("/")) {
            out.add("Leave out the leading /");
        }
        return out;
    }

    /** Whether every value is safe to put into a command. */
    public static boolean safe(Values v) {
        return v.player() != null && SAFE_NAME.matcher(v.player()).matches()
                && v.game() != null && SAFE_ID.matcher(v.game()).matches()
                && v.match() != null && SAFE_MATCH.matcher(v.match()).matches()
                && v.place() >= 0 && v.place() <= 10_000
                && (v.arena() == null || v.arena().isEmpty() || SAFE_ID.matcher(v.arena()).matches());
    }

    /** The command with its placeholders filled in; throws if the template or a value is unsafe. */
    public static String expand(String template, Values values) {
        if (!problems(template).isEmpty()) {
            throw new IllegalArgumentException("Invalid command template: " + problems(template));
        }
        if (!safe(values)) {
            throw new IllegalArgumentException("Unsafe placeholder value for " + values.uuid());
        }
        String out = template;
        for (Map.Entry<String, String> e : values.asMap().entrySet()) {
            out = out.replace("{" + e.getKey() + "}", e.getValue());
        }
        return out;
    }
}
