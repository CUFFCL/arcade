package com.cuffcl.arcade.fx;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.key.Key;
import org.junit.jupiter.api.Test;

/** The bundled resource pack must provide every arcade:* sound the plugin can play. */
class ResourcePackConsistencyTest {

    private static final Path PACK = Path.of("resourcepack");

    @Test
    void everyPackSoundHasAnEventAndAnOggFile() throws IOException {
        JsonObject events = JsonParser.parseString(
                Files.readString(PACK.resolve("assets/arcade/sounds.json"))).getAsJsonObject();
        List<String> problems = new ArrayList<>();
        for (var entry : SoundIds.defaults().entrySet()) {
            Key pack = entry.getValue().packSound();
            if (pack == null) {
                continue;
            }
            if (!pack.namespace().equals("arcade")) {
                problems.add(entry.getKey() + " uses foreign namespace " + pack);
                continue;
            }
            JsonObject event = events.getAsJsonObject(pack.value());
            if (event == null) {
                problems.add(entry.getKey() + " -> missing event " + pack.value());
                continue;
            }
            for (var sound : event.getAsJsonArray("sounds")) {
                String name = sound.isJsonObject() ? sound.getAsJsonObject().get("name").getAsString() : sound.getAsString();
                Path ogg = PACK.resolve("assets/arcade/sounds/" + name.substring(name.indexOf(':') + 1) + ".ogg");
                if (!Files.isRegularFile(ogg) || Files.size(ogg) < 1000) {
                    problems.add(pack.value() + " -> missing or empty " + ogg);
                }
            }
        }
        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }

    @Test
    void packMetadataTargetsTheSupportedVersion() throws IOException {
        JsonObject pack = JsonParser.parseString(Files.readString(PACK.resolve("pack.mcmeta")))
                .getAsJsonObject().getAsJsonObject("pack");
        assertTrue(pack.get("min_format").getAsInt() == 75, "1.21.11 uses resource pack format 75");
        assertTrue(Files.isRegularFile(PACK.resolve("assets/arcade/lang/en_us.json")), "subtitles for accessibility");
    }
}
