package com.cuffcl.arcade.command;

import com.cuffcl.arcade.ArcadeCore;
import com.cuffcl.arcade.game.GameDefinition;
import com.cuffcl.arcade.queue.QueueService;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

/** {@code /join [game]} and its configurable aliases. */
public final class JoinCommand implements TabExecutor {

    private final ArcadeCore core;
    private final QueueService queue;

    public JoinCommand(ArcadeCore core, QueueService queue) {
        this.core = core;
        this.queue = queue;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(core.messages().prefixed("command.player-only"));
            return true;
        }
        if (!player.hasPermission(Permissions.JOIN)) {
            player.sendMessage(core.messages().prefixed("command.no-permission"));
            return true;
        }
        queue.join(player, args.length > 0 ? args[0] : null);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            return Completions.filter(core.games().all().stream().map(GameDefinition::id).toList(), args[0]);
        }
        return List.of();
    }
}
