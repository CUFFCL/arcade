package com.cuffcl.arcade.command;

import com.cuffcl.arcade.ArcadeCore;
import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.arena.ArenaDraft;
import com.cuffcl.arcade.arena.ArenaSize;
import com.cuffcl.arcade.arena.ValidationReport;
import com.cuffcl.arcade.arena.setup.SetupService;
import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.game.GameDefinition;
import com.cuffcl.arcade.scheduler.EventScheduler;
import com.cuffcl.arcade.session.GameSession;
import com.cuffcl.arcade.session.SessionOptions;
import com.cuffcl.arcade.ui.SetupMenu;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** {@code /minigame setup ...}: guided arena creation and management. */
final class SetupCommand implements SubCommand {

    private static final List<String> ACTIONS = List.of("create", "edit", "validate", "test", "clone", "enable",
            "disable", "delete", "set", "add", "region", "value", "size", "capacity", "undo", "clear", "next", "back", "save",
            "cancel", "show", "wand", "pos1", "pos2", "selection");

    private final ArcadeCore core;
    private final SetupService setup;
    private final EventScheduler scheduler;

    SetupCommand(ArcadeCore core, SetupService setup, EventScheduler scheduler) {
        this.core = core;
        this.setup = setup;
        this.scheduler = scheduler;
    }

    @Override
    public String name() {
        return "setup";
    }

    @Override
    public String permission() {
        return Permissions.SETUP;
    }

    @Override
    public boolean playerOnly() {
        return true;
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
        Player player = (Player) sender;
        Messages m = core.messages();
        if (args.length == 0) {
            new SetupMenu(core, setup, this::test).open(player);
            return;
        }
        String action = args[0].toLowerCase(Locale.ROOT);
        switch (action) {
            case "create" -> {
                if (args.length < 3) {
                    usage(player, "/minigame setup create <game> <arenaId> [small|medium|large]");
                    return;
                }
                Optional<ArenaSize> size = args.length > 3
                        ? ArenaSize.parse(args[3]) : Optional.empty();
                if (args.length > 4 || args.length == 4 && size.isEmpty()) {
                    player.sendMessage(m.prefixed("setup.invalid-id"));
                    return;
                }
                Optional<GameDefinition> game = core.games().find(args[1]);
                if (game.isEmpty()) {
                    player.sendMessage(m.prefixed("setup.unknown-game", Messages.ph("game", args[1])));
                    return;
                }
                if (setup.create(player, game.get(), args[2]) && size.isPresent()) {
                    setup.setSize(player, size.get());
                }
            }
            case "edit" -> arena(player, args, 1).ifPresent(a -> setup.edit(player, a));
            case "validate" -> arena(player, args, 1).ifPresent(a -> setup.printReport(player, core.arenas().validate(a)));
            case "test" -> arena(player, args, 1).ifPresent(a -> test(player, a));
            case "clone" -> clone(player, args);
            case "enable", "disable" -> arena(player, args, 1).ifPresent(a -> toggle(player, a, action.equals("enable")));
            case "delete" -> delete(player, args);
            case "set" -> setup.primaryAction(player);
            case "add" -> setup.addPoint(player);
            case "region" -> setup.saveSelection(player);
            case "value" -> {
                if (args.length < 2) {
                    usage(player, "/minigame setup value <number>");
                    return;
                }
                try {
                    setup.setValue(player, Double.parseDouble(args[1]));
                } catch (NumberFormatException ex) {
                    usage(player, "/minigame setup value <number>");
                }
            }
            case "size" -> {
                Optional<ArenaSize> size = args.length > 1
                        ? ArenaSize.parse(args[1]) : Optional.empty();
                if (size.isEmpty()) {
                    usage(player, "/minigame setup size <small|medium|large|any>");
                    return;
                }
                setup.setSize(player, size.get());
            }
            case "capacity" -> {
                try {
                    if (args.length == 2 && args[1].equalsIgnoreCase("default")) {
                        setup.setCapacity(player, 0, 0);
                    } else {
                        int min = Integer.parseInt(args[1]);
                        int max = Integer.parseInt(args[2]);
                        if (min < 1 || max < min) {
                            throw new NumberFormatException();
                        }
                        setup.setCapacity(player, min, max);
                    }
                } catch (NumberFormatException | ArrayIndexOutOfBoundsException ex) {
                    usage(player, "/minigame setup capacity <min> <max>|default");
                }
            }
            case "undo" -> setup.undo(player);
            case "clear" -> setup.clear(player);
            case "next" -> setup.next(player);
            case "back" -> setup.back(player);
            case "show" -> {
                if (setup.session(player).isEmpty()) {
                    player.sendMessage(m.prefixed("setup.no-session"));
                    return;
                }
                setup.showStep(player);
            }
            case "save" -> setup.save(player, !(args.length > 1 && args[1].equalsIgnoreCase("disabled")));
            case "cancel" -> {
                if (setup.session(player).isEmpty()) {
                    player.sendMessage(m.prefixed("setup.no-session"));
                    return;
                }
                setup.end(player);
                player.sendMessage(m.prefixed("setup.cancelled"));
            }
            case "wand" -> setup.giveWand(player);
            case "pos1", "pos2" -> setup.cornerHere(player, action.equals("pos1"));
            case "selection" -> setup.showSelection(player);
            default -> usage(player, "/minigame setup <" + String.join("|", ACTIONS) + ">");
        }
    }

    private void usage(Player player, String usage) {
        player.sendMessage(core.messages().prefixed("command.usage", Messages.ph("usage", usage)));
    }

    private Optional<Arena> arena(Player player, String[] args, int index) {
        if (args.length <= index) {
            usage(player, "/minigame setup " + args[0] + " <arena>");
            return Optional.empty();
        }
        Optional<Arena> arena = core.arenas().get(args[index]);
        if (arena.isEmpty()) {
            player.sendMessage(core.messages().prefixed("setup.unknown-arena", Messages.ph("arena", args[index])));
        }
        return arena;
    }

    /** Starts a private test session on the arena and joins the staff member to it. */
    void test(Player player, Arena arena) {
        Messages m = core.messages();
        ValidationReport report = core.arenas().validate(arena);
        if (!report.isValid()) {
            setup.printReport(player, report);
            return;
        }
        if (core.sessions().sessionOf(player) != null) {
            player.sendMessage(m.prefixed("join.already-playing", Messages.ph("game", arena.gameId())));
            return;
        }
        EventScheduler.StartResult result = scheduler.startNow(arena.gameId(), arena.id(),
                SessionOptions.test(player.getName()));
        if (!result.ok()) {
            player.sendMessage(m.prefixed(result.errorKey(), Messages.ph("game", arena.gameId())));
            return;
        }
        GameSession session = result.session();
        session.join(player);
        player.sendMessage(m.prefixed("setup.test-started", Messages.ph("arena", arena.id()),
                Messages.ph("id", session.shortId())));
    }

    private void clone(Player player, String[] args) {
        Messages m = core.messages();
        if (args.length < 3) {
            usage(player, "/minigame setup clone <source> <newId> [here]");
            return;
        }
        Optional<Arena> source = core.arenas().get(args[1]);
        if (source.isEmpty()) {
            player.sendMessage(m.prefixed("setup.unknown-arena", Messages.ph("arena", args[1])));
            return;
        }
        String newId = args[2].toLowerCase(Locale.ROOT);
        if (!SetupService.validId(newId) || core.arenas().get(newId).isPresent()) {
            player.sendMessage(m.prefixed("setup.id-exists", Messages.ph("arena", newId)));
            return;
        }
        int dx = 0;
        int dy = 0;
        int dz = 0;
        String world = null;
        if (args.length > 3 && args[3].equalsIgnoreCase("here")) {
            Location here = player.getLocation();
            dx = here.getBlockX() - (int) Math.floor(source.get().center().x());
            dy = here.getBlockY() - (int) Math.floor(source.get().center().y());
            dz = here.getBlockZ() - (int) Math.floor(source.get().center().z());
            world = here.getWorld().getName();
        }
        ArenaDraft draft = source.get().toDraft().cloneTranslated(newId, dx, dy, dz, world);
        draft.build().ifPresent(core.arenas()::put);
        core.arenas().save();
        player.sendMessage(m.prefixed("setup.cloned", Messages.ph("source", source.get().id()), Messages.ph("arena", newId)));
        setup.printReport(player, core.arenas().validate(draft));
    }

    private void toggle(Player player, Arena arena, boolean enable) {
        Messages m = core.messages();
        if (enable && !core.arenas().validate(arena).isValid()) {
            setup.printReport(player, core.arenas().validate(arena));
            player.sendMessage(m.prefixed("setup.cannot-enable"));
            return;
        }
        core.arenas().put(arena.withEnabled(enable));
        core.arenas().save();
        player.sendMessage(m.prefixed(enable ? "setup.enabled" : "setup.disabled", Messages.ph("arena", arena.id())));
    }

    private void delete(Player player, String[] args) {
        Messages m = core.messages();
        Optional<Arena> arena = arena(player, args, 1);
        if (arena.isEmpty()) {
            return;
        }
        if (args.length < 3 || !args[2].equalsIgnoreCase("confirm")) {
            player.sendMessage(m.prefixed("setup-menu.delete-confirm-command", Messages.ph("arena", arena.get().id())));
            return;
        }
        if (core.arenas().isInUse(arena.get().id())) {
            player.sendMessage(m.prefixed("setup.arena-busy", Messages.ph("arena", arena.get().id())));
            return;
        }
        core.arenas().remove(arena.get().id());
        core.arenas().save();
        player.sendMessage(m.prefixed("setup.deleted", Messages.ph("arena", arena.get().id())));
    }

    @Override
    public List<String> complete(CommandSender sender, String[] args) {
        if (args.length == 1) {
            return ACTIONS;
        }
        String action = args[0].toLowerCase(Locale.ROOT);
        if (args.length == 2) {
            return switch (action) {
                case "create" -> core.games().all().stream().map(GameDefinition::id).toList();
                case "edit", "validate", "test", "clone", "enable", "disable", "delete" ->
                        core.arenas().all().stream().map(Arena::id).toList();
                case "save" -> List.of("disabled");
                case "size" -> List.of("small", "medium", "large", "any");
                case "capacity" -> List.of("default", "2", "7", "15");
                default -> List.of();
            };
        }
        if (args.length == 3 && action.equals("delete")) {
            return List.of("confirm");
        }
        if (args.length == 4 && action.equals("clone")) {
            return List.of("here");
        }
        if (args.length == 4 && action.equals("create")) {
            return List.of("small", "medium", "large");
        }
        return List.of();
    }
}
