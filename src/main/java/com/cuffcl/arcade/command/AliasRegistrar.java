package com.cuffcl.arcade.command;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.jetbrains.annotations.NotNull;

/** Registers extra, configurable command aliases that forward to an existing executor. */
public final class AliasRegistrar {

    private final String fallbackPrefix;
    private final Logger logger;

    public AliasRegistrar(String fallbackPrefix, Logger logger) {
        this.fallbackPrefix = fallbackPrefix;
        this.logger = logger;
    }

    public List<String> register(List<String> aliases, TabExecutor target, String permission, String description) {
        List<String> registered = new ArrayList<>();
        for (String raw : aliases) {
            String alias = raw.toLowerCase(Locale.ROOT).trim();
            if (!alias.matches("[a-z0-9_]{2,32}")) {
                logger.warning("Ignoring invalid command alias '" + raw + "'");
                continue;
            }
            if (Bukkit.getCommandMap().getCommand(alias) != null) {
                logger.info("Command alias '/" + alias + "' is already taken by another plugin; skipping it");
                continue;
            }
            Command command = new Command(alias, description, "/" + alias, List.of()) {
                @Override
                public boolean execute(@NotNull CommandSender sender, @NotNull String label, @NotNull String[] args) {
                    return target.onCommand(sender, this, label, args);
                }

                @Override
                public @NotNull List<String> tabComplete(@NotNull CommandSender sender, @NotNull String alias,
                                                         @NotNull String[] args) {
                    List<String> result = target.onTabComplete(sender, this, alias, args);
                    return result == null ? List.of() : result;
                }
            };
            command.setPermission(permission);
            Bukkit.getCommandMap().register(fallbackPrefix, command);
            registered.add(alias);
        }
        return registered;
    }
}
