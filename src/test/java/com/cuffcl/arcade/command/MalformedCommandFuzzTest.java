package com.cuffcl.arcade.command;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.support.ArcadeTestBase;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

/**
 * Every /minigame subcommand and second-level action, from tab completion, with hostile
 * arguments: none may end in an internal error ("An internal error occurred").
 */
class MalformedCommandFuzzTest extends ArcadeTestBase {

    private static final List<String> HOSTILE = List.of("", "x", "-1", "0", "NaN", "Infinity", "-Infinity", "1e309",
            "99999999999999999999", "ä€😀", "x".repeat(300), "../../plugins", "a:b:c", "%s%n%d", "null", "§c§l", "<red>",
            "\\", "'\"", "UPPER_CASE", "qa_x");

    private List<String> complete(CommandSender sender, String... args) {
        Command command = server.getCommandMap().getCommand("minigame");
        List<String> out = command.tabComplete(sender, "minigame", args);
        return out == null ? List.of() : out;
    }

    private void fuzz(CommandSender sender, List<String> failures) {
        Set<String> subs = new LinkedHashSet<>(complete(sender, ""));
        subs.remove("reload");
        int runs = 0;
        for (String sub : subs) {
            Set<String> actions = new LinkedHashSet<>(complete(sender, sub, ""));
            actions.add("");
            for (String action : actions) {
                if (action.equals("delete") || action.equals("confirm")) {
                    continue;
                }
                for (String bad : HOSTILE) {
                    String line = ("minigame " + sub + " " + action + " " + bad).replaceAll(" +", " ").trim();
                    try {
                        server.dispatchCommand(sender, line);
                    } catch (RuntimeException ex) {
                        Throwable cause = ex.getCause() == null ? ex : ex.getCause();
                        if (!cause.getClass().getName().contains("Unimplemented")) {
                            failures.add(line.substring(0, Math.min(90, line.length())) + " -> " + cause);
                        }
                    }
                    runs++;
                }
            }
        }
        assertTrue(runs > 300, "fuzzed " + runs + " command lines");
    }

    @Test
    void hostileArgumentsNeverCauseInternalErrors() {
        PlayerMock admin = server.addPlayer("Fuzzer");
        admin.setOp(true);
        admin.setGameMode(GameMode.CREATIVE);
        floor(arenaWorld, 0, 63, 0, 6);
        admin.teleport(new Location(arenaWorld, 0.5, 64, 0.5));
        List<String> failures = new ArrayList<>();
        fuzz(admin, failures);
        fuzz(server.getConsoleSender(), failures);
        assertTrue(failures.isEmpty(), failures.size() + " internal errors:\n" + String.join("\n",
                failures.subList(0, Math.min(25, failures.size()))));
    }
}
