package com.cuffcl.arcade.docs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Repository checks that need no extra build plugins: no unused imports, no stray temporary files,
 * and no text that reads like a conversation instead of documentation.
 */
class RepositoryHygieneTest {

    private static final Pattern IMPORT = Pattern.compile("^import (static )?([\\w.]+)\\.(\\w+);$", Pattern.MULTILINE);
    private static final Pattern CONVERSATIONAL = Pattern.compile(
            "(?i)\\b(the user (told|asked|wants|requested|said)|as requested by|requested by the user|claude|chatgpt|the ai agent|"
                    + "according to the prompt|i have implemented|we added this because)\\b");

    private static List<Path> files(String dir, String suffix) throws IOException {
        Path root = Path.of(dir);
        if (!Files.exists(root)) {
            return List.of();
        }
        try (Stream<Path> walk = Files.walk(root)) {
            return walk.filter(p -> p.toString().endsWith(suffix)).toList();
        }
    }

    @Test
    void everyImportIsUsed() throws IOException {
        List<String> unused = new ArrayList<>();
        List<Path> sources = new ArrayList<>(files("src/main/java", ".java"));
        sources.addAll(files("src/test/java", ".java"));
        assertTrue(sources.size() > 100, "the check saw the sources: " + sources.size());
        for (Path file : sources) {
            String text = Files.readString(file, StandardCharsets.UTF_8);
            String body = IMPORT.matcher(text).replaceAll("");
            Matcher m = IMPORT.matcher(text);
            while (m.find()) {
                String name = m.group(3);
                if (!Pattern.compile("\\b" + Pattern.quote(name) + "\\b").matcher(body).find()) {
                    unused.add(file + ": " + m.group());
                }
            }
        }
        assertEquals(List.of(), unused);
    }

    @Test
    void noTemporaryFilesAreInTheSourceTree() throws IOException {
        List<String> stray = new ArrayList<>();
        for (String dir : List.of("src", "docs", "qa", "tools", "skript", "resourcepack/assets", "maps")) {
            Path root = Path.of(dir);
            if (!Files.exists(root)) {
                continue;
            }
            try (Stream<Path> walk = Files.walk(root)) {
                // build output, dependencies and caches are ignored by .gitignore and never committed
                walk.filter(Files::isRegularFile).map(Path::toString)
                        .filter(n -> !n.matches("(?i).*[\\\\/](build|node_modules|__pycache__)[\\\\/].*"))
                        .filter(n -> n.matches("(?i).*(\\.tmp|\\.bak|\\.orig|\\.rej|\\.swp|~|\\.log|\\.class)$"))
                        .forEach(stray::add);
            }
        }
        assertEquals(List.of(), stray);
    }

    @Test
    void documentationAndCodeDescribeTheSoftwareNotAConversation() throws IOException {
        List<Path> texts = new ArrayList<>();
        texts.add(Path.of("README.md"));
        texts.add(Path.of("CHANGELOG.md"));
        texts.addAll(files("docs", ".md"));
        texts.addAll(files("src/main/java", ".java"));
        texts.addAll(files("src/main/resources", ".yml"));
        texts.addAll(files("skript", ".sk"));
        List<String> found = new ArrayList<>();
        for (Path p : texts) {
            String[] lines = Files.readString(p, StandardCharsets.UTF_8).split("\\R");
            for (int i = 0; i < lines.length; i++) {
                if (CONVERSATIONAL.matcher(lines[i]).find()) {
                    found.add(p + ":" + (i + 1) + ": " + lines[i].trim());
                }
            }
        }
        assertEquals(List.of(), found);
    }
}
