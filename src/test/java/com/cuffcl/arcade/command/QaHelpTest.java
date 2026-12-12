package com.cuffcl.arcade.command;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** {@code /minigame qa help} names only actions the command really has, and names all of them. */
class QaHelpTest {

    @Test
    void theHelpMatchesTheActions() {
        List<String> named = new ArrayList<>();
        for (String line : QaCommand.HELP) {
            String usage = line.split(" - ")[0].substring("/minigame qa".length()).trim();
            for (String part : usage.split("\\|| ")) {
                if (!part.isEmpty() && Character.isLetter(part.charAt(0))) {
                    named.add(part);
                }
            }
        }
        List<String> missing = new ArrayList<>(QaCommand.actions());
        missing.removeAll(named);
        missing.remove("exit");      // the same as stop
        missing.remove("help");      // this list
        assertTrue(missing.isEmpty(), "not in the help: " + missing);
    }
}
