package com.cuffcl.arcade.reward.studio;

import com.cuffcl.arcade.api.RewardActionHandler;
import com.cuffcl.arcade.api.event.ArcadeRewardActionEvent;
import com.cuffcl.arcade.reward.EconomyRewardProvider;
import com.cuffcl.arcade.reward.provider.VaultPermissionProvider;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/**
 * Delivers one Reward Studio reward on the main thread. A reward that needs the player at home (items,
 * XP, player commands) or room in their inventory is WAITING, not failed: it stays in the ledger and is
 * delivered when they are back, have room, or join again.
 */
public final class StudioDelivery {

    /** Delivery result. */
    public enum Result { DELIVERED, WAITING, FAILED }

    /** Result and a sentence for staff and the audit log. */
    public record Outcome(Result result, String detail) {

        static Outcome ok(String detail) {
            return new Outcome(Result.DELIVERED, detail);
        }

        static Outcome waiting(String detail) {
            return new Outcome(Result.WAITING, detail);
        }

        static Outcome failed(String detail) {
            return new Outcome(Result.FAILED, detail);
        }
    }

    /** What delivery needs from the plugin. */
    public record Env(EconomyRewardProvider economy, VaultPermissionProvider permissions, Predicate<Player> atHome,
                      Map<String, RewardActionHandler> actions, String bridgeCommand, Logger logger) { }

    private StudioDelivery() {
    }

    public static Outcome deliver(StudioReward r, Placeholders.Values v, Env env, boolean test) {
        try {
            return switch (r.type()) {
                case ITEM -> item(r, v, env);
                case XP -> xp(r, v, env);
                case MONEY -> money(r, v, env, test);
                case PERMISSION -> permission(r, v, env, test);
                case CONSOLE_COMMAND -> console(r, v, test);
                case PLAYER_COMMAND -> playerCommand(r, v, env, test);
                case CUSTOM_ACTION -> action(r, v, env, test);
            };
        } catch (RuntimeException ex) {
            env.logger().log(Level.SEVERE, "Reward " + r.id() + " (" + r.type() + ") failed for " + v.uuid(), ex);
            return Outcome.failed("error: " + ex.getClass().getSimpleName());
        }
    }

    private static Player home(Placeholders.Values v, Env env) {
        Player p = Bukkit.getPlayer(v.uuid());
        return p != null && p.isOnline() && env.atHome().test(p) ? p : null;
    }

    private static Outcome item(StudioReward r, Placeholders.Values v, Env env) {
        ItemStack item = ItemCodec.decode(r.data());
        if (item == null || item.getType().isAir()) {
            return Outcome.failed("the saved item cannot be read on this server version");
        }
        Player p = home(v, env);
        if (p == null) {
            return Outcome.waiting("waiting until the player is back in their own world");
        }
        List<ItemStack> stacks = stacks(item, r.amount());
        if (!fits(p, stacks)) {
            return Outcome.waiting("inventory full: kept until there is room (/minigame claim)");
        }
        var left = p.getInventory().addItem(stacks.toArray(ItemStack[]::new));
        if (!left.isEmpty()) {
            // cannot happen after fits(); never drop or lose items, never give twice
            left.values().forEach(rest -> p.getWorld().dropItemNaturally(p.getLocation(), rest));
            env.logger().warning("Reward item for " + p.getName() + " did not fit after the check; dropped at their feet");
        }
        return Outcome.ok(r.amount() + "x " + item.getType().name().toLowerCase(Locale.ROOT));
    }

    static List<ItemStack> stacks(ItemStack item, long amount) {
        List<ItemStack> out = new ArrayList<>();
        int max = Math.max(1, item.getMaxStackSize());
        long left = amount;
        while (left > 0) {
            ItemStack s = item.clone();
            int n = (int) Math.min(max, left);
            s.setAmount(n);
            out.add(s);
            left -= n;
        }
        return out;
    }

    /** Whether every stack fits into the player's main inventory, checked on a copy. */
    static boolean fits(Player p, List<ItemStack> stacks) {
        Inventory copy = Bukkit.createInventory(null, 36);
        ItemStack[] contents = p.getInventory().getStorageContents();
        for (int i = 0; i < Math.min(36, contents.length); i++) {
            copy.setItem(i, contents[i] == null ? null : contents[i].clone());
        }
        List<ItemStack> clones = new ArrayList<>();
        stacks.forEach(s -> clones.add(s.clone()));
        return copy.addItem(clones.toArray(ItemStack[]::new)).isEmpty();
    }

    private static Outcome xp(StudioReward r, Placeholders.Values v, Env env) {
        Player p = home(v, env);
        if (p == null) {
            return Outcome.waiting("waiting until the player is back in their own world");
        }
        p.giveExp((int) Math.min(Integer.MAX_VALUE, r.amount()));
        return Outcome.ok(r.amount() + " XP");
    }

    private static Outcome money(StudioReward r, Placeholders.Values v, Env env, boolean test) {
        EconomyRewardProvider eco = env.economy();
        if (eco == null || !eco.isAvailable()) {
            return Outcome.failed("no economy: install Vault and an economy plugin");
        }
        if (test) {
            return Outcome.ok("would pay " + r.amount() + " through " + eco.id());
        }
        OfflinePlayer player = Bukkit.getOfflinePlayer(v.uuid());
        return eco.deposit(player, r.amount()) ? Outcome.ok("paid " + r.amount() + " through " + eco.id())
                : Outcome.failed("the economy refused the payment");
    }

    private static Outcome permission(StudioReward r, Placeholders.Values v, Env env, boolean test) {
        if (env.permissions() == null) {
            return Outcome.failed("no permission plugin through Vault: use a console command instead");
        }
        if (test) {
            return Outcome.ok("would grant " + r.data());
        }
        return env.permissions().grant(Bukkit.getOfflinePlayer(v.uuid()), r.data()) ? Outcome.ok("granted " + r.data())
                : Outcome.failed("the permission plugin refused " + r.data());
    }

    private static Outcome console(StudioReward r, Placeholders.Values v, boolean test) {
        String command = Placeholders.expand(r.data(), v);
        String label = command.split(" ", 2)[0];
        if (Bukkit.getCommandMap().getCommand(label) == null) {
            return Outcome.failed("no command '" + label + "' on this server");
        }
        if (test) {
            return Outcome.ok("would run: " + command);
        }
        // external commands cannot promise exactly-once: the ledger makes sure it is dispatched once
        return Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command) ? Outcome.ok("ran: " + command)
                : Outcome.failed("the command reported failure: " + command);
    }

    private static Outcome playerCommand(StudioReward r, Placeholders.Values v, Env env, boolean test) {
        String command = Placeholders.expand(r.data(), v);
        Player p = home(v, env);
        if (p == null) {
            return Outcome.waiting("waiting until the player is back in their own world");
        }
        if (test) {
            return Outcome.ok("would run as " + p.getName() + ": " + command);
        }
        return p.performCommand(command) ? Outcome.ok("ran as " + p.getName() + ": " + command)
                : Outcome.failed("the command reported failure: " + command);
    }

    private static Outcome action(StudioReward r, Placeholders.Values v, Env env, boolean test) {
        String id = r.data();
        List<String> receivers = new ArrayList<>();
        RewardActionHandler handler = env.actions().get(id);
        if (handler != null) {
            boolean ok = handler.run(new RewardActionHandler.Context(id, r.params(), v.uuid(), v.player(), v.game(), v.match(),
                    v.place(), test));
            if (!ok) {
                return Outcome.failed("the plugin handling '" + id + "' reported failure");
            }
            receivers.add("plugin handler");
        }
        ArcadeRewardActionEvent event = new ArcadeRewardActionEvent(id, r.params(), v.uuid(), v.player(), v.game(), v.match(),
                v.place(), test);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isHandled()) {
            receivers.add("event listener");
        }
        Command bridge = env.bridgeCommand() == null || env.bridgeCommand().isEmpty() ? null
                : Bukkit.getCommandMap().getCommand(env.bridgeCommand());
        if (bridge != null && Placeholders.safe(v)) {
            StringBuilder cmd = new StringBuilder(env.bridgeCommand()).append(' ').append(id).append(' ').append(v.player())
                    .append(' ').append(v.uuid()).append(' ').append(v.game()).append(' ').append(v.match()).append(' ')
                    .append(v.place()).append(' ').append(test ? "test" : "live");
            r.params().forEach((k, val) -> cmd.append(' ').append(k).append('=').append(val));
            if (Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.toString())) {
                receivers.add("script command /" + env.bridgeCommand());
            }
        }
        if (receivers.isEmpty()) {
            return Outcome.failed("nothing handled action '" + id + "': no plugin, listener or /" + env.bridgeCommand()
                    + " command");
        }
        return Outcome.ok("action '" + id + "' received by " + String.join(", ", receivers));
    }
}
