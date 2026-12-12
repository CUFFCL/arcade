package com.cuffcl.arcade.config;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

/**
 * The countdown shows each game's instruction as the title's subtitle for all five seconds. A
 * subtitle is drawn at twice the GUI scale, so at the automatic GUI scale on a 1080p screen only
 * about 40 characters fit across; longer lines are cut off at both edges.
 */
class CountdownTextTest {

    static final int SUBTITLE_CHARS = 38;
    static final int TITLE_CHARS = 14;

    private static String plain(String miniMessage) {
        return miniMessage.replaceAll("<[^>]+>", "");
    }

    @Test
    void everyInstructionAndNameCardFitsOnScreen() throws Exception {
        YamlConfiguration yaml = DefaultConfigTest.bundled("messages.yml");
        ConfigurationSection games = yaml.getConfigurationSection("games");
        List<String> problems = new ArrayList<>();
        int checked = 0;
        for (String id : games.getKeys(false)) {
            String instruction = games.getString(id + ".instruction");
            if (instruction == null) {
                continue;
            }
            checked++;
            String text = plain(instruction);
            if (text.length() > SUBTITLE_CHARS) {
                problems.add(id + ": instruction is " + text.length() + " characters: " + text);
            }
            if (instruction.contains("<bold>")) {
                problems.add(id + ": a bold instruction is wider; keep the subtitle regular");
            }
            String title = plain(games.getString(id + ".title", ""));
            if (title.length() > TITLE_CHARS) {
                problems.add(id + ": name card is " + title.length() + " characters: " + title);
            }
        }
        assertTrue(checked >= 11, "all eleven games have an instruction, found " + checked);
        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }
}
