package com.cuffcl.arcade.fx;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The committed pack matches what build_pack.py generates: every .ogg is a sound event of its
 * folder, every event's files exist, earlier event names are aliases, the index the plugin bundles
 * covers every event, and all audio is mono Ogg Vorbis.
 */
class ResourcePackStructureTest {

    private static final Path ROOT = Path.of("resourcepack");
    private static final Path SOUNDS = ROOT.resolve("assets/arcade/sounds");
    private static final Set<String> FOLDERS = Set.of("global", "hot_potato", "blast_ball", "pulse_tiles", "hexfall",
            "beacon_blitz", "core_collapse", "meteor_panic", "simon_says", "simon_voice", "void_gaze", "rift_run",
            "time_bomb");

    private static JsonObject json(Path path) throws IOException {
        return JsonParser.parseString(Files.readString(path)).getAsJsonObject();
    }

    private static List<Path> oggs() throws IOException {
        try (Stream<Path> files = Files.walk(SOUNDS)) {
            return files.filter(p -> p.toString().endsWith(".ogg")).sorted().toList();
        }
    }

    @Test
    void everyFileIsAnEventOfItsGameFolder() throws IOException {
        JsonObject events = json(ROOT.resolve("assets/arcade/sounds.json"));
        Set<String> fromFiles = new HashSet<>();
        for (Path ogg : oggs()) {
            Path rel = SOUNDS.relativize(ogg);
            assertEquals(2, rel.getNameCount(), "sounds/<folder>/<name>.ogg: " + rel);
            String folder = rel.getName(0).toString();
            String name = rel.getName(1).toString().replace(".ogg", "");
            assertTrue(FOLDERS.contains(folder), "known folder: " + folder);
            assertTrue(name.matches("[a-z0-9_]+"), "lower-case name: " + name);
            String event = folder + "." + name.split("__")[0];
            fromFiles.add(event);
            assertTrue(events.has(event), "sounds.json has " + event + " (run resourcepack/build_pack.py)");
        }
        for (Map.Entry<String, JsonElement> e : events.entrySet()) {
            for (JsonElement s : e.getValue().getAsJsonObject().getAsJsonArray("sounds")) {
                JsonObject sound = s.getAsJsonObject();
                String name = sound.get("name").getAsString().substring("arcade:".length());
                if (sound.has("type") && sound.get("type").getAsString().equals("event")) {
                    assertTrue(events.has(name) && fromFiles.contains(name), e.getKey() + " aliases a real event");
                } else {
                    assertTrue(Files.isRegularFile(SOUNDS.resolve(name + ".ogg")), name + ".ogg exists");
                }
            }
        }
        for (String old : List.of("arcade.countdown", "arcade.go", "arcade.stinger", "potato.explode", "core.charge",
                "simon.correct", "simon_says.let_the_games_begin", "simon_says.wrong")) {
            assertTrue(events.has(old), "earlier event name kept as an alias: " + old);
        }
    }

    @Test
    void theBundledIndexCoversEveryEvent() throws IOException {
        JsonObject events = json(ROOT.resolve("assets/arcade/sounds.json"));
        JsonObject index = json(ROOT.resolve("sound-index.json")).getAsJsonObject("events");
        for (String event : events.keySet()) {
            assertTrue(index.has(event), "sound-index.json has " + event);
            assertTrue(index.getAsJsonObject(event).get("ticks").getAsInt() > 0);
        }
    }

    @Test
    void allAudioIsMonoOggVorbis() throws IOException {
        List<String> bad = new ArrayList<>();
        for (Path ogg : oggs()) {
            byte[] data = Files.readAllBytes(ogg);
            String head = new String(data, 0, Math.min(data.length, 200), StandardCharsets.ISO_8859_1);
            int i = head.indexOf("\u0001vorbis");
            if (!head.startsWith("OggS") || i < 0 || data[i + 11] != 1) {
                bad.add(SOUNDS.relativize(ogg).toString());
            }
        }
        assertTrue(bad.isEmpty(), "not mono Ogg Vorbis: " + bad);
    }
}
