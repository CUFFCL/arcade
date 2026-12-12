package com.cuffcl.arcade.command;

import java.util.List;
import org.bukkit.command.CommandSender;

/** One {@code /minigame <name>} sub command. */
interface SubCommand {

    String name();

    /** Required permission or {@code null} for everyone. */
    String permission();

    boolean playerOnly();

    /** Whether this command shows up in tab completion for the sender. */
    default boolean visibleTo(CommandSender sender) {
        return permission() == null || sender.hasPermission(permission());
    }

    void execute(CommandSender sender, String[] args);

    default List<String> complete(CommandSender sender, String[] args) {
        return List.of();
    }
}
