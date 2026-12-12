package com.cuffcl.arcade.command;

import com.cuffcl.arcade.ArcadeCore;
import com.cuffcl.arcade.arena.setup.SetupService;
import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.fx.EffectsProfile;
import com.cuffcl.arcade.game.GameDefinition;
import com.cuffcl.arcade.qa.QaService;
import com.cuffcl.arcade.queue.QueueService;
import com.cuffcl.arcade.scheduler.EventScheduler;
import com.cuffcl.arcade.session.GameSession;
import com.cuffcl.arcade.storage.ProfileData;
import com.cuffcl.arcade.ui.GameStatsMenu;
import com.cuffcl.arcade.ui.MainMenu;
import com.cuffcl.arcade.ui.studio.StudioUi;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

/** Root {@code /minigame} command dispatching to player, staff and setup sub commands. */
public final class MinigameCommand implements TabExecutor {

    private final ArcadeCore core;
    private final QueueService queue;
    private final EventScheduler scheduler;
    private final Map<String, SubCommand> commands = new LinkedHashMap<>();

    public MinigameCommand(ArcadeCore core, QueueService queue, EventScheduler scheduler, SetupService setup,
                           QaService qa, Runnable reload) {
        this.core = core;
        this.queue = queue;
        this.scheduler = scheduler;
        register(simple("join", Permissions.JOIN, true, (s, a) -> queue.join((Player) s, a.length > 0 ? a[0] : null),
                (s, a) -> a.length == 1 ? gameIds() : List.of()));
        register(simple("leave", null, true, (s, a) -> queue.leave((Player) s), null));
        register(simple("menu", null, true, (s, a) -> openMenu((Player) s), null));
        register(simple("stats", Permissions.STATS, false, this::stats,
                (s, a) -> a.length == 1 ? onlineNames() : List.of()));
        register(simple("cinematics", null, true, this::cinematics, null));
        register(simple("effects", null, true, this::effects,
                (s, a) -> a.length == 1 ? List.of("low", "normal", "high") : List.of()));
        register(simple("sounds", null, true, (s, a) -> toggle((Player) s, a, "sounds"),
                (s, a) -> a.length == 1 ? List.of("on", "off") : List.of()));
        register(simple("invites", null, true, (s, a) -> toggle((Player) s, a, "invites"),
                (s, a) -> a.length == 1 ? List.of("on", "off") : List.of()));
        register(simple("skip", null, true, (s, a) -> {
            GameSession session = core.sessions().sessionOf((Player) s);
            if (session != null) {
                session.voteSkip((Player) s);
            }
        }, null));
        register(simple("spectate", null, true, this::spectate,
                (s, a) -> a.length == 1 ? List.of("next", "prev", "free") : List.of()));
        AdminCommands admin = new AdminCommands(core, scheduler, reload);
        for (SubCommand command : admin.commands()) {
            register(command);
        }
        SetupCommand setupCommand = new SetupCommand(core, setup, scheduler);
        register(setupCommand);
        register(new ArenaCommand(core, setup, setupCommand::test));
        register(new QaCommand(core, qa));
    }

    /** {@code /minigame version}: which build, jar hash and resource pack this server runs. */
    /** {@code /minigame rewards} (the Reward Studio, its audit log) and {@code /minigame claim}. */
    public void addRewardCommands(StudioUi studio) {
        register(simple("rewards", Permissions.REWARDS, false, (s, a) -> {
            if (a.length > 0 && a[0].equalsIgnoreCase("log")) {
                int n = 15;
                if (a.length > 1) {
                    try {
                        n = Math.max(1, Math.min(100, Integer.parseInt(a[1])));
                    } catch (NumberFormatException ignored) {
                        // keep the default
                    }
                }
                int lines = n;
                Bukkit.getScheduler().runTaskAsynchronously(core.plugin(), () -> {
                    List<String> tail = core.studio().tail(lines);
                    Bukkit.getScheduler().runTask(core.plugin(), () -> {
                        s.sendMessage(core.messages().get("rewards.log-header", Messages.ph("count", tail.size())));
                        tail.forEach(line -> s.sendMessage(Component.text(line,
                                NamedTextColor.GRAY)));
                    });
                });
                return;
            }
            if (a.length > 0 && a[0].equalsIgnoreCase("reload")) {
                core.studio().load();
                s.sendMessage(core.messages().get("rewards.reloaded", Messages.ph("issues", core.studio().issues().size())));
                return;
            }
            if (!(s instanceof Player player)) {
                s.sendMessage(core.messages().get("rewards.players-only"));
                return;
            }
            studio.open(player);
        }, (s, a) -> a.length == 1 ? List.of("log", "reload") : List.of()));
        register(simple("claim", Permissions.CLAIM, true, (s, a) -> {
            Player player = (Player) s;
            if (core.sessions().sessionOf(player) != null) {
                s.sendMessage(core.messages().get("rewards.claim-in-match"));
                return;
            }
            int before = core.rewards().waitingCount(player.getUniqueId());
            core.rewards().retryPending(player);
            int after = core.rewards().waitingCount(player.getUniqueId());
            s.sendMessage(core.messages().get(after == 0 ? "rewards.claim-done" : "rewards.claim-still",
                    Messages.ph("count", before - after), Messages.ph("left", after)));
        }, null));
    }

    public void addVersionCommand(Supplier<List<String>> lines) {
        register(simple("version", Permissions.ADMIN, false, (s, a) -> {
            boolean first = true;
            for (String line : lines.get()) {
                s.sendMessage(Component.text(line,
                        first ? NamedTextColor.GOLD
                                : NamedTextColor.GRAY));
                first = false;
            }
        }, null));
    }

    private void register(SubCommand command) {
        commands.put(command.name(), command);
    }

    static SubCommand simple(String name, String permission, boolean playerOnly,
                             BiConsumer<CommandSender, String[]> executor,
                             BiFunction<CommandSender, String[], List<String>> completer) {
        return new SubCommand() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public String permission() {
                return permission;
            }

            @Override
            public boolean playerOnly() {
                return playerOnly;
            }

            @Override
            public void execute(CommandSender sender, String[] args) {
                executor.accept(sender, args);
            }

            @Override
            public List<String> complete(CommandSender sender, String[] args) {
                return completer == null ? List.of() : completer.apply(sender, args);
            }
        };
    }

    private List<String> gameIds() {
        return core.games().all().stream().map(GameDefinition::id).toList();
    }

    private static List<String> onlineNames() {
        return Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
    }

    public void openMenu(Player player) {
        new MainMenu(core, queue, scheduler, player).open(player);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        Messages m = core.messages();
        if (args.length == 0) {
            if (sender instanceof Player player) {
                openMenu(player);
            } else {
                sendHelp(sender);
            }
            return true;
        }
        SubCommand sub = commands.get(args[0].toLowerCase(Locale.ROOT));
        if (sub == null && !"help".equalsIgnoreCase(args[0])) {
            sender.sendMessage(m.prefixed("command.unknown-subcommand", Messages.ph("input", args[0])));
        }
        if (sub == null) {
            sendHelp(sender);
            return true;
        }
        if (sub.permission() != null && !sender.hasPermission(sub.permission())) {
            sender.sendMessage(m.prefixed("command.no-permission"));
            return true;
        }
        if (sub.playerOnly() && !(sender instanceof Player)) {
            sender.sendMessage(m.prefixed("command.player-only"));
            return true;
        }
        sub.execute(sender, Arrays.copyOfRange(args, 1, args.length));
        return true;
    }

    private void sendHelp(CommandSender sender) {
        Messages m = core.messages();
        for (Component line : m.lines("command.help")) {
            sender.sendMessage(line);
        }
        if (sender.hasPermission(Permissions.ADMIN) || sender.hasPermission(Permissions.SETUP)) {
            for (Component line : m.lines("command.help-admin")) {
                sender.sendMessage(line);
            }
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> visible = new ArrayList<>();
            for (SubCommand sub : commands.values()) {
                if (sub.visibleTo(sender)) {
                    visible.add(sub.name());
                }
            }
            return Completions.filter(visible, args[0]);
        }
        SubCommand sub = commands.get(args[0].toLowerCase(Locale.ROOT));
        if (sub == null || !sub.visibleTo(sender)) {
            return List.of();
        }
        String[] rest = Arrays.copyOfRange(args, 1, args.length);
        return Completions.filter(sub.complete(sender, rest), rest[rest.length - 1]);
    }

    // ------------------------------------------------------------------ player sub commands

    private void stats(CommandSender sender, String[] args) {
        Messages m = core.messages();
        Player target;
        if (args.length > 0) {
            target = Bukkit.getPlayerExact(args[0]);
            if (target == null) {
                sender.sendMessage(m.prefixed("command.player-not-found", Messages.ph("player", args[0])));
                return;
            }
        } else if (sender instanceof Player p) {
            target = p;
        } else {
            sender.sendMessage(m.prefixed("command.player-only"));
            return;
        }
        if (sender instanceof Player viewer && viewer.equals(target)) {
            new GameStatsMenu(core, viewer, null).open(viewer);
            return;
        }
        ProfileData d = core.profiles().get(target);
        sender.sendMessage(m.prefixed("command.stats-line", Messages.ph("player", target.getName()),
                Messages.ph("games", d.gamesPlayed), Messages.ph("wins", d.wins), Messages.ph("top3", d.top3),
                Messages.ph("streak", d.streak), Messages.ph("tokens", d.tokens)));
    }

    private void cinematics(CommandSender sender, String[] args) {
        // intros play every match for everyone; a player skips one only with the skip vote
        sender.sendMessage(core.messages().prefixed("command.intros-always"));
    }

    private void effects(CommandSender sender, String[] args) {
        Player player = (Player) sender;
        Messages m = core.messages();
        if (args.length < 1) {
            player.sendMessage(m.prefixed("command.usage", Messages.ph("usage", "/minigame effects <low|normal|high>")));
            return;
        }
        try {
            EffectsProfile profile = EffectsProfile.valueOf(args[0].toUpperCase(Locale.ROOT));
            core.profiles().get(player).effects = profile;
            core.profiles().markDirty(player.getUniqueId());
            player.sendMessage(m.prefixed("command.setting-changed", Messages.ph("setting", "Effects"),
                    Messages.ph("value", profile.name())));
        } catch (IllegalArgumentException ex) {
            player.sendMessage(m.prefixed("command.usage", Messages.ph("usage", "/minigame effects <low|normal|high>")));
        }
    }

    private void toggle(Player player, String[] args, String setting) {
        Messages m = core.messages();
        ProfileData d = core.profiles().get(player);
        boolean current = setting.equals("sounds") ? d.sounds : d.invites;
        boolean value = args.length > 0 ? args[0].equalsIgnoreCase("on") : !current;
        if (setting.equals("sounds")) {
            d.sounds = value;
        } else {
            d.invites = value;
        }
        core.profiles().markDirty(player.getUniqueId());
        player.sendMessage(m.prefixed("command.setting-changed",
                Messages.ph("setting", setting.substring(0, 1).toUpperCase(Locale.ROOT) + setting.substring(1)),
                Messages.ph("value", value ? "ON" : "OFF")));
    }

    private void spectate(CommandSender sender, String[] args) {
        Player player = (Player) sender;
        GameSession session = core.sessions().sessionOf(player);
        if (session == null || session.isAlive(player.getUniqueId())) {
            player.sendMessage(core.messages().prefixed("spectator.not-spectating"));
            return;
        }
        String mode = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "next";
        switch (mode) {
            case "prev" -> core.spectators().cycle(session, player, -1);
            case "free" -> core.spectators().freeCamera(session, player);
            default -> core.spectators().cycle(session, player, 1);
        }
    }
}
