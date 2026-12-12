package com.cuffcl.arcade.config;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

/**
 * Scans the sources for literal message keys and verifies each one exists in the bundled
 * messages.yml, so no player ever sees a raw key.
 */
class MessageKeyCoverageTest {

    private static final Pattern GLOBAL = Pattern.compile(
            "(?:prefixed|\\.get|\\.lines|\\.raw)\\(\"([a-z][a-z0-9_.-]+\\.[a-z0-9_.-]+)\"");
    private static final Pattern GAME = Pattern.compile("(?:ctx\\.message|gameMessage)\\(\"([a-z][a-z0-9-]*)\"");
    private static final Pattern GAME_TERNARY = Pattern.compile("ctx\\.message\\([^;]*?\\?\\s*\"([a-z0-9-]+)\"\\s*:\\s*\"([a-z0-9-]+)\"");

    @Test
    void everyReferencedKeyExists() throws Exception {
        YamlConfiguration yaml = DefaultConfigTest.bundled("messages.yml");
        List<String> missing = new ArrayList<>();
        Path root = Path.of("src/main/java/com/cuffcl/arcade");
        try (Stream<Path> files = Files.walk(root)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                String source = read(file);
                Matcher m = GLOBAL.matcher(source);
                while (m.find()) {
                    String key = m.group(1);
                    if (key.endsWith(".yml") || key.endsWith("-")) {
                        continue;
                    }
                    if (!yaml.contains(key) && !key.startsWith("games.") && !key.contains("result.")) {
                        missing.add(file.getFileName() + ": " + key);
                    }
                }
                String gameId = gameIdOf(file);
                if (gameId == null) {
                    continue;
                }
                List<String> keys = new ArrayList<>();
                Matcher g = GAME.matcher(source);
                while (g.find()) {
                    keys.add(g.group(1));
                }
                Matcher t = GAME_TERNARY.matcher(source);
                while (t.find()) {
                    keys.add(t.group(1));
                    keys.add(t.group(2));
                }
                for (String key : keys) {
                    if (key.endsWith("-")) {
                        continue;
                    }
                    if (!yaml.contains("games." + gameId + "." + key) && !yaml.contains("games.common." + key)) {
                        missing.add(gameId + ": " + key);
                    }
                }
            }
        }
        assertTrue(missing.isEmpty(), "Missing message keys: " + missing);
    }

    @Test
    void setupResultKeysExist() throws Exception {
        YamlConfiguration yaml = DefaultConfigTest.bundled("messages.yml");
        // Every refusal the setup session can return; "set" and "added" use the setup.saved.* lines.
        for (String r : List.of("full", "wrong-kind", "no-selection", "missing-corner1", "missing-corner2", "different-worlds",
                "other-world", "too-large", "too-small", "outside-bounds", "spectator-far", "out-of-range", "use-value",
                "undone", "cleared")) {
            assertTrue(yaml.contains("setup.outcome." + r), r);
        }
        for (String r : List.of("point", "region", "value", "point-added", "region-added")) {
            assertTrue(yaml.contains("setup.saved." + r), r);
        }
        for (int phase = 2; phase <= 4; phase++) {
            assertTrue(yaml.contains("games.simon_says.phase-" + phase));
        }
    }

    private static String gameIdOf(Path file) throws IOException {
        if (!file.toString().replace('\\', '/').contains("/game/games/")) {
            return null;
        }
        Matcher m = Pattern.compile("public static final String ID = \"([a-z_]+)\"").matcher(read(file));
        if (m.find()) {
            return m.group(1);
        }
        return null;
    }

    private static String read(Path file) throws IOException {
        return Files.readString(file);
    }
}
