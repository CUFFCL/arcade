package com.cuffcl.arcade.docs;

import com.cuffcl.arcade.arena.ArenaSize;
import com.cuffcl.arcade.config.ArcadeSettings;
import com.cuffcl.arcade.config.ConfigIssues;
import com.cuffcl.arcade.config.ConfigReader;
import com.cuffcl.arcade.support.ArcadeTestBase;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The documentation says what the plugin really does: commands, permissions, settings, links and examples. */
class DocsAccuracyTest extends ArcadeTestBase {

    private static final Path DOCS = Path.of("docs");
    private static final Path COMMANDS = DOCS.resolve("COMMANDS_AND_PERMISSIONS.md");
    /** A command in backticks, or alone on a line of a fenced block. */
    private static final Pattern CODE = Pattern.compile("`(/[^`]+)`|(?m)^\\s*(/(?:minigame|mg) [^\\n`|]+)$");
    private static final Pattern LINK = Pattern.compile("\\[[^\\]]*\\]\\(([^)\\s]+)\\)");

    private static String read(Path p) {
        try {
            return Files.readString(p, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new AssertionError("Cannot read " + p, ex);
        }
    }

    private static List<Path> allDocs() throws IOException {
        List<Path> out = new ArrayList<>();
        out.add(Path.of("README.md"));
        try (Stream<Path> files = Files.list(DOCS)) {
            files.filter(p -> p.toString().endsWith(".md")).forEach(out::add);
        }
        return out;
    }

    private List<String> offered(String... args) {
        PlayerMock op = server.addPlayer("Op" + server.getOnlinePlayers().size());
        op.setOp(true);
        var command = plugin.getCommand("minigame");
        return command.getTabCompleter().onTabComplete(op, command, "minigame", args);
    }

    @Test
    void everyPartOfTheDocumentationSetExists() {
        for (String name : List.of("GETTING_STARTED", "INSTALLATION", "SERVER_CONFIGURATION", "ADMIN_GUIDE", "PLAYER_GUIDE", "ARENA_SETUP",
                "SMART_ARENA_SYSTEM", "GAMES", "COMMANDS_AND_PERMISSIONS", "RESOURCE_PACK", "STAFF_TESTING", "TROUBLESHOOTING", "FAQ",
                "HUMAN_PLAYTEST", "REWARD_STUDIO", "SKRIPT_INTEGRATION", "PERFORMANCE")) {
            assertTrue(Files.exists(DOCS.resolve(name + ".md")), name);
        }
    }

    @Test
    void everyRegisteredCommandIsDocumented() {
        String doc = read(COMMANDS);
        for (String sub : offered("")) {
            assertTrue(doc.contains("/minigame " + sub), "/minigame " + sub + " is missing from the command reference");
        }
        for (String action : offered("arena", "")) {
            assertTrue(doc.contains("/minigame arena " + action), "/minigame arena " + action);
        }
        for (String action : offered("setup", "")) {
            assertTrue(doc.contains("/minigame setup " + action), "/minigame setup " + action);
        }
        for (String action : offered("qa", "")) {
            assertTrue(doc.contains("/minigame qa " + action) || doc.contains("`" + action + "` does the same"), "/minigame qa " + action);
        }
        assertTrue(doc.contains("/minigames") && doc.contains("/join") && doc.contains("/mg"));
    }

    @Test
    void everyMinigameCommandInTheDocsExists() throws IOException {
        Set<String> subs = new HashSet<>(offered(""));
        subs.add("help");
        Set<String> arena = new HashSet<>(offered("arena", ""));
        Set<String> setup = new HashSet<>(offered("setup", ""));
        Set<String> qa = new HashSet<>(offered("qa", ""));
        List<String> wrong = new ArrayList<>();
        for (Path doc : allDocs()) {
            if (doc.getFileName().toString().matches("BUG_TRACKER.*|CHANGELOG.*")) {
                continue;
            }
            Matcher m = CODE.matcher(read(doc));
            while (m.find()) {
                String found = m.group(1) != null ? m.group(1) : m.group(2);
                String[] parts = found.trim().split("\\s+");
                if (!parts[0].equals("/minigame") && !parts[0].equals("/mg") || parts.length < 2) {
                    continue;
                }
                String sub = parts[1].toLowerCase(Locale.ROOT);
                if (sub.startsWith("<") || sub.contains("|")) {
                    continue;
                }
                if (!subs.contains(sub)) {
                    wrong.add(doc + ": " + found);
                } else if (parts.length > 2 && !parts[2].startsWith("<") && !parts[2].startsWith("[")) {
                    Set<String> actions = switch (sub) {
                        case "arena" -> arena;
                        case "setup" -> setup;
                        case "qa" -> qa;
                        default -> null;
                    };
                    for (String action : parts[2].split("\\\\?\\|")) {
                        if (actions != null && !actions.contains(action.toLowerCase(Locale.ROOT))) {
                            wrong.add(doc + ": " + found);
                        }
                    }
                }
            }
        }
        assertEquals(List.of(), wrong, "documented commands that do not exist");
    }

    @Test
    void everyPermissionNodeIsDocumented() throws Exception {
        String doc = read(COMMANDS);
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(read(Path.of("src/main/resources/plugin.yml")));
        var perms = yaml.getConfigurationSection("permissions");
        // node names contain dots, so they are read from the file's lines
        for (String line : read(Path.of("src/main/resources/plugin.yml")).split("\\R")) {
            Matcher m = Pattern.compile("^  (arcade\\.[a-z*]+):$").matcher(line);
            if (m.find()) {
                assertTrue(doc.contains("`" + m.group(1) + "`"), m.group(1));
            }
        }
        assertTrue(perms != null);
    }

    @Test
    void everyGameHasItsFullEntry() {
        String doc = read(DOCS.resolve("GAMES.md"));
        String setup = read(DOCS.resolve("ARENA_SETUP.md"));
        for (var def : core.games().all()) {
            int at = doc.indexOf("(`" + def.id() + "`)");
            assertTrue(at >= 0, def.id() + " is missing from the game guide");
            int next = doc.indexOf("\n## ", at);
            String entry = next < 0 ? doc.substring(at) : doc.substring(at, next);
            for (String part : List.of("**Objective:**", "**How to win:**", "**Controls:**", "**Overtime:**", "**Arena:**", "**Settings:**", "**Test it:**")) {
                assertTrue(entry.contains(part), def.id() + " has no " + part);
            }
            assertTrue(setup.contains("### " + def.displayName()), def.id() + " has no arena checklist");
        }
    }

    @Test
    void theSettingsNamedInTheGameGuideExist() {
        String games = read(Path.of("src/main/resources/games.yml"));
        String doc = read(DOCS.resolve("GAMES.md"));
        Matcher settings = Pattern.compile("\\*\\*Settings:\\*\\*([^\\n]+)").matcher(doc);
        int checked = 0;
        while (settings.find()) {
            Matcher key = Pattern.compile("`([a-z0-9\\-]+)`").matcher(settings.group(1));
            while (key.find()) {
                assertTrue(games.contains(key.group(1) + ":"), key.group(1) + " is not in games.yml");
                checked++;
            }
        }
        assertTrue(checked > 40, "the check saw the settings: " + checked);
    }

    @Test
    void everyTopLevelSectionOfConfigIsExplained() throws Exception {
        String doc = read(DOCS.resolve("SERVER_CONFIGURATION.md"));
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString(read(Path.of("src/main/resources/config.yml")));
        for (String key : config.getKeys(false)) {
            assertTrue(doc.contains(key), key + " is not explained");
            var section = config.getConfigurationSection(key);
            if (section != null && !key.equals("storage")) {
                for (String sub : section.getKeys(false)) {
                    assertTrue(doc.contains("`" + sub + "`"), key + "." + sub + " is not explained");
                }
            }
        }
    }

    @Test
    void everyLinkInTheDocsPointsAtSomething() throws IOException {
        List<String> broken = new ArrayList<>();
        for (Path doc : allDocs()) {
            String text = read(doc);
            Matcher m = LINK.matcher(text);
            while (m.find()) {
                String target = m.group(1);
                if (target.startsWith("http")) {
                    continue;
                }
                String file = target.contains("#") ? target.substring(0, target.indexOf('#')) : target;
                String anchor = target.contains("#") ? target.substring(target.indexOf('#') + 1) : null;
                Path resolved = file.isEmpty() ? doc : doc.resolveSibling(file).normalize();
                if (!Files.exists(resolved)) {
                    broken.add(doc + " -> " + target);
                } else if (anchor != null && resolved.toString().endsWith(".md") && !anchors(read(resolved)).contains(anchor)) {
                    broken.add(doc + " -> " + target + " (no such heading)");
                }
            }
        }
        assertEquals(List.of(), broken);
    }

    private static Set<String> anchors(String markdown) {
        Set<String> out = new HashSet<>();
        for (String line : markdown.split("\\R")) {
            if (line.startsWith("#")) {
                String heading = line.replaceFirst("^#+\\s*", "").trim().toLowerCase(Locale.ROOT);
                out.add(heading.replaceAll("[^a-z0-9 \\-]", "").replace(' ', '-'));
            }
        }
        return out;
    }

    @Test
    void everyYamlExampleInTheDocsParses() throws Exception {
        Pattern block = Pattern.compile("```yaml\\R(.*?)```", Pattern.DOTALL);
        int checked = 0;
        for (Path doc : allDocs()) {
            Matcher m = block.matcher(read(doc));
            while (m.find()) {
                YamlConfiguration yaml = new YamlConfiguration();
                try {
                    yaml.loadFromString(m.group(1));
                } catch (InvalidConfigurationException ex) {
                    throw new AssertionError(doc + " has YAML that does not parse:\n" + m.group(1), ex);
                }
                checked++;
            }
        }
        assertTrue(checked >= 4, "the check saw the examples: " + checked);
    }

    @Test
    void theSmartArenaConfigExampleIsAcceptedWithoutAWarningAndMatchesTheDefaults() throws Exception {
        String doc = read(DOCS.resolve("SMART_ARENA_SYSTEM.md"));
        Matcher m = Pattern.compile("```yaml\\R(arena-selection:.*?)```", Pattern.DOTALL).matcher(doc);
        assertTrue(m.find(), "the global example is there");
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(m.group(1));
        ConfigIssues issues = new ConfigIssues();
        ArcadeSettings settings = ArcadeSettings.load(new ConfigReader(yaml, "config.yml", issues));
        assertEquals(List.of(), issues.all(), "the documented example is valid");
        YamlConfiguration bundled = new YamlConfiguration();
        bundled.loadFromString(read(Path.of("src/main/resources/config.yml")));
        assertEquals(new TreeSet<>(bundled.getConfigurationSection("arena-selection").getKeys(true)),
                new TreeSet<>(yaml.getConfigurationSection("arena-selection").getKeys(true)),
                "the example has exactly the real keys: a misspelt one would just be ignored");
        assertEquals(core.settings().arenaSelection(), settings.arenaSelection(), "and it shows the real defaults");
        assertEquals(6, settings.arenaSelection().ranges().get(ArenaSize.SMALL).max());
    }

    @Test
    void thePerGameExampleIsAccepted() throws Exception {
        String doc = read(DOCS.resolve("SMART_ARENA_SYSTEM.md"));
        Matcher m = Pattern.compile("```yaml\\R(games:\\R  simon_says:.*?)```", Pattern.DOTALL).matcher(doc);
        assertTrue(m.find());
        Path games = plugin.getDataFolder().toPath().resolve("games.yml");
        Files.writeString(games, m.group(1));
        var snapshot = core.config().loadNow();
        assertFalse(snapshot.issues().all().stream().anyMatch(i -> i.toString().contains("arena-selection")), snapshot.issues().all().toString());
        var hp = snapshot.game("hot_potato").arenaSelection();
        assertEquals(40, hp.ranges().get(ArenaSize.LARGE).max());
    }

    @Test
    void theArenaYamlExampleLoads() throws Exception {
        String doc = read(DOCS.resolve("SMART_ARENA_SYSTEM.md"));
        Matcher m = Pattern.compile("```yaml\\R(arenas:.*?)```", Pattern.DOTALL).matcher(doc);
        assertTrue(m.find());
        Path file = plugin.getDataFolder().toPath().resolve("arenas.yml");
        Files.writeString(file, m.group(1));
        core.arenas().loadNow();
        var arena = core.arenas().get("hexfall_big").orElseThrow();
        assertEquals(ArenaSize.LARGE, arena.profile().size());
        assertEquals("Crystal Spire", arena.displayName());
        assertEquals(24, arena.profile().recommendedPlayers());
    }
}
