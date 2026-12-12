package com.cuffcl.arcade.command;

import com.cuffcl.arcade.ArcadeCore;
import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.arena.ArenaManager;
import com.cuffcl.arcade.arena.ArenaProfile;
import com.cuffcl.arcade.arena.ArenaSize;
import com.cuffcl.arcade.arena.ValidationReport;
import com.cuffcl.arcade.arena.selection.SelectionRules;
import com.cuffcl.arcade.arena.setup.SetupService;
import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.game.GameDefinition;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.function.BiConsumer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * {@code /minigame arena ...}: looks at arenas and manages their size, capacity and selection. Creating
 * arenas and their points and regions stays in {@code /minigame setup}. Everything but {@code test}
 * also works from the console.
 */
final class ArenaCommand implements SubCommand {

    private static final List<String> VIEW = List.of("list", "info", "validate", "preview");
    private static final List<String> EDIT = List.of("size", "capacity", "recommended", "weight", "name", "tag", "enable",
            "disable", "test");
    private static final List<String> SIZES = List.of("small", "medium", "large", "any");

    private final ArcadeCore core;
    private final SetupService setup;
    private final BiConsumer<Player, Arena> tester;

    ArenaCommand(ArcadeCore core, SetupService setup, BiConsumer<Player, Arena> tester) {
        this.core = core;
        this.setup = setup;
        this.tester = tester;
    }

    @Override
    public String name() {
        return "arena";
    }

    /** Checked per action in {@link #execute}. */
    @Override
    public String permission() {
        return null;
    }

    @Override
    public boolean playerOnly() {
        return false;
    }

    @Override
    public boolean visibleTo(CommandSender sender) {
        return canView(sender) || sender.hasPermission(Permissions.START);
    }

    private static boolean canView(CommandSender s) {
        return s.hasPermission(Permissions.ADMIN) || s.hasPermission(Permissions.SETUP);
    }

    private static boolean allowed(CommandSender s, String action) {
        if (VIEW.contains(action)) {
            return canView(s);
        }
        if (action.equals("select")) {
            return s.hasPermission(Permissions.START);
        }
        return s.hasPermission(Permissions.SETUP);
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
        Messages m = core.messages();
        String action = args.length == 0 ? "list" : args[0].toLowerCase(Locale.ROOT);
        if (!VIEW.contains(action) && !EDIT.contains(action) && !action.equals("select")) {
            usage(sender);
            return;
        }
        if (!allowed(sender, action)) {
            sender.sendMessage(m.prefixed("command.no-permission"));
            return;
        }
        switch (action) {
            case "list" -> list(sender, args.length > 1 ? args[1] : null);
            case "info" -> arena(sender, args, "info <arena>").ifPresent(a -> info(sender, a));
            case "validate" -> arena(sender, args, "validate <arena>").ifPresent(a -> setup.printReport(sender, core.arenas().validate(a)));
            case "preview" -> preview(sender, args);
            case "size" -> size(sender, args);
            case "capacity" -> capacity(sender, args);
            case "recommended" -> recommended(sender, args);
            case "weight" -> weight(sender, args);
            case "name" -> name(sender, args);
            case "tag" -> tag(sender, args);
            case "enable", "disable" -> arena(sender, args, action + " <arena>").ifPresent(a -> toggle(sender, a, action.equals("enable")));
            case "test" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(m.prefixed("command.player-only"));
                    return;
                }
                arena(sender, args, "test <arena>").ifPresent(a -> tester.accept(player, a));
            }
            case "select" -> select(sender, args);
            default -> usage(sender);
        }
    }

    private void usage(CommandSender sender) {
        send(sender, "/minigame arena <list|info|validate|preview|size|capacity|recommended|weight|name|tag|enable|disable|test|select>");
    }

    private void send(CommandSender sender, String usage) {
        sender.sendMessage(core.messages().prefixed("command.usage", Messages.ph("usage", usage)));
    }

    private Optional<Arena> arena(CommandSender sender, String[] args, String usage) {
        if (args.length < 2) {
            send(sender, "/minigame arena " + usage);
            return Optional.empty();
        }
        Optional<Arena> arena = core.arenas().get(args[1]);
        if (arena.isEmpty()) {
            sender.sendMessage(core.messages().prefixed("setup.unknown-arena", Messages.ph("arena", args[1])));
        }
        return arena;
    }

    private String capacityText(Arena arena) {
        ArenaManager.Capacity c = core.arenas().capacityOf(arena);
        return c.min() + "-" + c.max();
    }

    private String availability(Arena arena) {
        return core.arenas().isInUse(arena.id()) ? "in use" : "free";
    }

    private void list(CommandSender sender, String filterRaw) {
        Messages m = core.messages();
        String filter = filterRaw == null ? null : filterRaw.toLowerCase(Locale.ROOT);
        sender.sendMessage(m.get("arena.list-header"));
        int count = 0;
        for (Arena arena : core.arenas().all()) {
            if (filter != null && !arena.gameId().equals(filter)) {
                continue;
            }
            ValidationReport report = core.arenas().validate(arena);
            count++;
            sender.sendMessage(m.get("arena.list-line", Messages.ph("arena", arena.id()), Messages.ph("game", arena.gameId()),
                    Messages.ph("world", arena.worldName()), Messages.ph("size", arena.profile().size().name()),
                    Messages.ph("capacity", capacityText(arena)),
                    Messages.comp("status", m.get(!arena.enabled() ? "arena.status-disabled"
                            : report.isValid() ? "arena.status-ready" : "arena.status-invalid")),
                    Messages.ph("busy", core.arenas().isInUse(arena.id()) ? " (in use)" : "")));
        }
        if (count == 0) {
            sender.sendMessage(m.get("arena.list-empty"));
        }
    }

    private void info(CommandSender sender, Arena arena) {
        Messages m = core.messages();
        ArenaProfile p = arena.profile();
        ValidationReport report = core.arenas().validate(arena);
        for (var line : m.lines("arena.info", Messages.ph("arena", arena.id()), Messages.ph("name", arena.displayName()),
                Messages.ph("game", arena.gameId()), Messages.ph("world", arena.worldName()), Messages.ph("size", p.size().name()),
                Messages.ph("capacity", capacityText(arena)),
                Messages.ph("own", p.maxPlayers() > 0 || p.minPlayers() > 0 ? "set on this arena"
                        : p.size() == ArenaSize.ANY ? "from the game's limits" : "from the " + p.size() + " range"),
                Messages.ph("recommended", p.recommendedPlayers() > 0 ? String.valueOf(p.recommendedPlayers()) : "none"),
                Messages.ph("weight", String.valueOf(p.weight())),
                Messages.ph("tags", p.tags().isEmpty() ? "none" : String.join(", ", p.tags())),
                Messages.ph("enabled", arena.enabled() ? "yes" : "no"),
                Messages.ph("valid", report.isValid() ? "yes" : "no, " + report.failures().size() + " problem(s)"),
                Messages.ph("availability", availability(arena)),
                Messages.ph("version", p.setupVersion()))) {
            sender.sendMessage(line);
        }
    }

    /** Which arena would be chosen for this many players right now, and why not the others. Changes nothing. */
    private void preview(CommandSender sender, String[] args) {
        Messages m = core.messages();
        Optional<GameDefinition> game = args.length > 2 ? core.games().find(args[1]) : Optional.empty();
        Integer players = args.length > 2 ? parseInt(args[2]) : null;
        if (game.isEmpty() || players == null || players < 1) {
            send(sender, "/minigame arena preview <game> <players>");
            return;
        }
        ArenaManager.Decision d = core.arenas().select(game.get().id(), players, null, new Random());
        sender.sendMessage(m.get("arena.preview-header", Messages.ph("game", game.get().id()), Messages.ph("players", players),
                Messages.ph("size", String.valueOf(d.preferredSize()))));
        if (d.arena().isPresent()) {
            sender.sendMessage(m.get("arena.preview-chosen", Messages.ph("arena", d.arena().get().id()),
                    Messages.ph("capacity", capacityText(d.arena().get())), Messages.ph("fit", String.valueOf(d.fit()))));
        } else {
            sender.sendMessage(m.get("arena.preview-none"));
        }
        for (Map.Entry<String, String> e : d.rejected().entrySet()) {
            sender.sendMessage(m.get("arena.preview-other", Messages.ph("arena", e.getKey()), Messages.ph("reason", e.getValue())));
        }
        List<String> recent = core.arenas().recentlyPlayed(game.get().id());
        if (!recent.isEmpty()) {
            sender.sendMessage(m.get("arena.preview-recent", Messages.ph("arenas", String.join(", ", recent))));
        }
    }

    private void apply(CommandSender sender, Arena arena, ArenaProfile profile) {
        core.arenas().put(arena.withProfile(profile));
        core.arenas().save();
        Arena updated = core.arenas().get(arena.id()).orElse(arena);
        sender.sendMessage(core.messages().prefixed("arena.updated", Messages.ph("arena", updated.id()),
                Messages.ph("size", updated.profile().size().name()), Messages.ph("capacity", capacityText(updated))));
        ValidationReport report = core.arenas().validate(updated);
        if (!report.isValid() || !report.warnings().isEmpty()) {
            setup.printReport(sender, report);
        }
    }

    private void size(CommandSender sender, String[] args) {
        Optional<Arena> arena = arena(sender, args, "size <arena> <small|medium|large|any>");
        if (arena.isEmpty()) {
            return;
        }
        Optional<ArenaSize> size = args.length > 2 ? ArenaSize.parse(args[2]) : Optional.empty();
        if (size.isEmpty()) {
            send(sender, "/minigame arena size <arena> <small|medium|large|any>");
            return;
        }
        apply(sender, arena.get(), arena.get().profile().withSize(size.get()));
    }

    private void capacity(CommandSender sender, String[] args) {
        Optional<Arena> arena = arena(sender, args, "capacity <arena> <min> <max>|default");
        if (arena.isEmpty()) {
            return;
        }
        if (args.length > 2 && args[2].equalsIgnoreCase("default")) {
            apply(sender, arena.get(), arena.get().profile().withCapacity(0, 0));
            return;
        }
        Integer min = args.length > 3 ? parseInt(args[2]) : null;
        Integer max = args.length > 3 ? parseInt(args[3]) : null;
        if (min == null || max == null || min < 1 || max < min || max > ArenaProfile.MAX_CAPACITY) {
            send(sender, "/minigame arena capacity <arena> <min> <max>|default (1 <= min <= max <= " + ArenaProfile.MAX_CAPACITY + ")");
            return;
        }
        apply(sender, arena.get(), arena.get().profile().withCapacity(min, max));
    }

    private void recommended(CommandSender sender, String[] args) {
        Optional<Arena> arena = arena(sender, args, "recommended <arena> <players>|none");
        if (arena.isEmpty()) {
            return;
        }
        if (args.length > 2 && args[2].equalsIgnoreCase("none")) {
            apply(sender, arena.get(), arena.get().profile().withRecommended(0));
            return;
        }
        Integer value = args.length > 2 ? parseInt(args[2]) : null;
        if (value == null || value < 1) {
            send(sender, "/minigame arena recommended <arena> <players>|none");
            return;
        }
        apply(sender, arena.get(), arena.get().profile().withRecommended(value));
    }

    private void weight(CommandSender sender, String[] args) {
        Optional<Arena> arena = arena(sender, args, "weight <arena> <number>");
        if (arena.isEmpty()) {
            return;
        }
        double value;
        try {
            value = args.length > 2 ? Double.parseDouble(args[2]) : -1;
        } catch (NumberFormatException ex) {
            value = -1;
        }
        if (!(value > 0) || Double.isInfinite(value)) {
            send(sender, "/minigame arena weight <arena> <number above 0>");
            return;
        }
        apply(sender, arena.get(), arena.get().profile().withWeight(value));
    }

    private void name(CommandSender sender, String[] args) {
        Optional<Arena> arena = arena(sender, args, "name <arena> <display name>|default");
        if (arena.isEmpty()) {
            return;
        }
        if (args.length < 3) {
            send(sender, "/minigame arena name <arena> <display name>|default");
            return;
        }
        String joined = String.join(" ", List.of(args).subList(2, args.length)).trim();
        apply(sender, arena.get(), arena.get().profile().withDisplayName(joined.equalsIgnoreCase("default") ? null : joined));
    }

    private void tag(CommandSender sender, String[] args) {
        Optional<Arena> arena = arena(sender, args, "tag <arena> <add|remove> <tag>");
        if (arena.isEmpty()) {
            return;
        }
        if (args.length < 4 || !(args[2].equalsIgnoreCase("add") || args[2].equalsIgnoreCase("remove"))
                || !args[3].matches("[A-Za-z0-9_\\-]{1,32}")) {
            send(sender, "/minigame arena tag <arena> <add|remove> <tag>");
            return;
        }
        apply(sender, arena.get(), arena.get().profile().withTag(args[3], args[2].equalsIgnoreCase("add")));
    }

    private void toggle(CommandSender sender, Arena arena, boolean enable) {
        Messages m = core.messages();
        ValidationReport report = core.arenas().validate(arena);
        if (enable && !report.isValid()) {
            setup.printReport(sender, report);
            sender.sendMessage(m.prefixed("setup.cannot-enable"));
            return;
        }
        core.arenas().put(arena.withEnabled(enable));
        core.arenas().save();
        sender.sendMessage(m.prefixed(enable ? "setup.enabled" : "setup.disabled", Messages.ph("arena", arena.id())));
    }

    private void select(CommandSender sender, String[] args) {
        Messages m = core.messages();
        Optional<GameDefinition> game = args.length > 2 ? core.games().find(args[1]) : Optional.empty();
        if (game.isEmpty()) {
            send(sender, "/minigame arena select <game> <arena>|auto");
            return;
        }
        SelectionRules rules = core.settings().arenaSelection();
        if (!rules.allowManualOverride()) {
            sender.sendMessage(m.prefixed("start.manual-disabled"));
            return;
        }
        String gameId = game.get().id();
        if (args[2].equalsIgnoreCase("auto")) {
            core.arenas().forceNext(gameId, null);
            sender.sendMessage(m.prefixed("arena.select-auto", Messages.ph("game", gameId)));
            return;
        }
        Optional<Arena> arena = core.arenas().get(args[2]);
        if (arena.isEmpty() || !arena.get().gameId().equals(gameId)) {
            sender.sendMessage(m.prefixed("start.unknown-arena"));
            return;
        }
        if (!arena.get().enabled() || !core.arenas().validate(arena.get()).isValid()) {
            sender.sendMessage(m.prefixed("start.arena-invalid"));
            return;
        }
        core.arenas().forceNext(gameId, arena.get().id());
        sender.sendMessage(m.prefixed("arena.select-set", Messages.ph("game", gameId), Messages.ph("arena", arena.get().id()),
                Messages.ph("capacity", capacityText(arena.get()))));
    }

    private static Integer parseInt(String raw) {
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    @Override
    public List<String> complete(CommandSender sender, String[] args) {
        if (args.length == 1) {
            List<String> out = new ArrayList<>();
            for (String action : VIEW) {
                if (allowed(sender, action)) {
                    out.add(action);
                }
            }
            for (String action : EDIT) {
                if (allowed(sender, action)) {
                    out.add(action);
                }
            }
            if (allowed(sender, "select")) {
                out.add("select");
            }
            return out;
        }
        String action = args[0].toLowerCase(Locale.ROOT);
        if (!allowed(sender, action)) {
            return List.of();
        }
        List<String> gameIds = core.games().all().stream().map(GameDefinition::id).toList();
        if (args.length == 2) {
            return switch (action) {
                case "list", "preview", "select" -> gameIds;
                case "info", "validate", "size", "capacity", "recommended", "weight", "name", "tag", "enable", "disable", "test" ->
                        core.arenas().all().stream().map(Arena::id).toList();
                default -> List.of();
            };
        }
        if (args.length == 3) {
            return switch (action) {
                case "size" -> SIZES;
                case "capacity" -> List.of("default", "2", "7", "15");
                case "recommended" -> List.of("none", "4", "10", "20");
                case "weight" -> List.of("0.5", "1", "2");
                case "name" -> List.of("default");
                case "tag" -> List.of("add", "remove");
                case "preview" -> List.of("2", "4", "6", "10", "20");
                case "select" -> {
                    List<String> out = new ArrayList<>(core.arenas().forGame(args[1].toLowerCase(Locale.ROOT)).stream().map(Arena::id).toList());
                    out.add("auto");
                    yield out;
                }
                default -> List.of();
            };
        }
        if (args.length == 4 && action.equals("capacity")) {
            return List.of("6", "14", "30");
        }
        if (args.length == 4 && action.equals("tag") && args[2].equalsIgnoreCase("remove")) {
            return core.arenas().get(args[1]).map(a -> List.copyOf(a.profile().tags())).orElse(List.of());
        }
        return List.of();
    }
}
