package com.cuffcl.arcade.command;

import com.cuffcl.arcade.ArcadeCore;
import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.game.GameDefinition;
import com.cuffcl.arcade.scheduler.EventScheduler;
import com.cuffcl.arcade.session.GameSession;
import com.cuffcl.arcade.session.SessionOptions;
import com.cuffcl.arcade.util.Ticks;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** Staff commands: start, stop, schedule, next, kick, arena list, debug, reload. */
final class AdminCommands {

    private final ArcadeCore core;
    private final EventScheduler scheduler;
    private final Runnable reload;

    AdminCommands(ArcadeCore core, EventScheduler scheduler, Runnable reload) {
        this.core = core;
        this.scheduler = scheduler;
        this.reload = reload;
    }

    List<SubCommand> commands() {
        List<SubCommand> list = new ArrayList<>();
        list.add(MinigameCommand.simple("start", Permissions.START, false, this::start, this::completeStart));
        list.add(MinigameCommand.simple("schedule", Permissions.START, false, this::schedule,
                (s, a) -> a.length == 1 ? gameIds() : List.of()));
        list.add(MinigameCommand.simple("next", Permissions.START, false, this::next,
                (s, a) -> a.length == 1 ? List.of("30", "60", "300") : List.of()));
        list.add(MinigameCommand.simple("stop", Permissions.ADMIN, false, this::stop,
                (s, a) -> a.length == 1 ? sessionIds() : List.of()));
        list.add(MinigameCommand.simple("overtime", Permissions.ADMIN, false, this::overtime,
                (s, a) -> a.length == 1 ? sessionIds() : List.of()));
        list.add(MinigameCommand.simple("kick", Permissions.ADMIN, false, this::kick,
                (s, a) -> a.length == 1 ? Bukkit.getOnlinePlayers().stream().map(Player::getName).toList() : List.of()));
        list.add(MinigameCommand.simple("debug", Permissions.ADMIN, false, this::debug, null));
        list.add(MinigameCommand.simple("reload", Permissions.RELOAD, false, (s, a) -> {
            reload.run();
            s.sendMessage(core.messages().prefixed("command.reloading"));
        }, null));
        return list;
    }

    private List<String> gameIds() {
        return core.games().all().stream().map(GameDefinition::id).toList();
    }

    private List<String> sessionIds() {
        return core.sessions().all().stream().map(GameSession::shortId).toList();
    }

    private List<String> completeStart(CommandSender sender, String[] args) {
        if (args.length == 1) {
            return gameIds();
        }
        if (args.length == 2) {
            return core.arenas().forGame(args[0].toLowerCase(Locale.ROOT)).stream().map(Arena::id).toList();
        }
        return List.of();
    }

    private void start(CommandSender sender, String[] args) {
        Messages m = core.messages();
        if (args.length < 1) {
            sender.sendMessage(m.prefixed("command.usage", Messages.ph("usage", "/minigame start <game> [arena]")));
            return;
        }
        EventScheduler.StartResult result = scheduler.startNow(args[0], args.length > 1 ? args[1] : null,
                SessionOptions.forced(sender.getName()));
        if (result.ok() && !result.session().isArenaFixed()) {
            sender.sendMessage(m.prefixed("start.started-auto", Messages.ph("game", result.session().displayName()),
                    Messages.ph("id", result.session().shortId())));
        } else if (result.ok()) {
            sender.sendMessage(m.prefixed("start.started", Messages.ph("game", result.session().displayName()),
                    Messages.ph("arena", result.session().arenaId()), Messages.ph("id", result.session().shortId())));
        } else {
            sender.sendMessage(m.prefixed(result.errorKey(), Messages.ph("game", args[0])));
        }
    }

    private void schedule(CommandSender sender, String[] args) {
        Messages m = core.messages();
        if (args.length < 1 || core.games().find(args[0]).isEmpty()) {
            sender.sendMessage(m.prefixed("command.usage", Messages.ph("usage", "/minigame schedule <game>")));
            return;
        }
        String id = core.games().find(args[0]).get().id();
        if (core.arenas().available(id).isEmpty()) {
            sender.sendMessage(m.prefixed("start.no-arena", Messages.ph("game", id)));
            return;
        }
        scheduler.scheduleNext(id);
        sender.sendMessage(m.prefixed(scheduler.automaticEnabled() ? "start.scheduled" : "start.scheduled-paused",
                Messages.ph("game", id), Messages.ph("minutes", scheduler.minutesUntilNext())));
    }

    private void next(CommandSender sender, String[] args) {
        Messages m = core.messages();
        long seconds;
        try {
            seconds = args.length > 0 ? Long.parseLong(args[0]) : 30;
        } catch (NumberFormatException ex) {
            sender.sendMessage(m.prefixed("command.usage", Messages.ph("usage", "/minigame next <seconds>")));
            return;
        }
        long clamped = Math.max(5, Math.min(86_400, seconds));
        scheduler.setNextIn(clamped);
        sender.sendMessage(m.prefixed("start.next-set", Messages.ph("seconds", clamped)));
    }

    private void stop(CommandSender sender, String[] args) {
        Messages m = core.messages();
        List<GameSession> targets = new ArrayList<>();
        if (args.length > 0) {
            core.sessions().find(args[0]).ifPresent(targets::add);
        } else {
            targets.addAll(core.sessions().snapshot());
        }
        if (targets.isEmpty()) {
            sender.sendMessage(m.prefixed("stop.none"));
            return;
        }
        for (GameSession session : targets) {
            session.stop(GameSession.StopReason.ADMIN);
            sender.sendMessage(m.prefixed("stop.stopped", Messages.ph("id", session.shortId()),
                    Messages.ph("game", session.displayName())));
        }
    }

    private void overtime(CommandSender sender, String[] args) {
        Messages m = core.messages();
        List<GameSession> targets = new ArrayList<>();
        if (args.length > 0) {
            core.sessions().find(args[0]).ifPresent(targets::add);
        } else {
            targets.addAll(core.sessions().snapshot());
        }
        boolean any = false;
        for (GameSession session : targets) {
            if (session.forceOvertime()) {
                any = true;
                sender.sendMessage(m.prefixed("stop.overtime", Messages.ph("id", session.shortId())));
            }
        }
        if (!any) {
            sender.sendMessage(m.prefixed("stop.none"));
        }
    }

    private void kick(CommandSender sender, String[] args) {
        Messages m = core.messages();
        Player target = args.length > 0 ? Bukkit.getPlayerExact(args[0]) : null;
        if (target == null) {
            sender.sendMessage(m.prefixed("command.player-not-found", Messages.ph("player", args.length > 0 ? args[0] : "?")));
            return;
        }
        GameSession session = core.sessions().sessionOf(target);
        if (session == null || !session.leave(target)) {
            sender.sendMessage(m.prefixed("leave.not-in-event"));
            return;
        }
        sender.sendMessage(m.prefixed("stop.kicked", Messages.ph("player", target.getName())));
    }

    private void debug(CommandSender sender, String[] args) {
        Messages m = core.messages();
        List<Component> lines = new ArrayList<>();
        lines.add(m.get("debug.header"));
        lines.add(m.get("debug.overview", Messages.ph("sessions", core.sessions().all().size()),
                Messages.ph("bound", core.sessions().boundPlayers()),
                Messages.ph("manager_avg", String.format(Locale.ROOT, "%.3f", core.debug().managerTimer().averageMillis())),
                Messages.ph("manager_max", String.format(Locale.ROOT, "%.3f", core.debug().managerTimer().maxMillis()))));
        for (GameSession s : core.sessions().all()) {
            int alive = s.alivePlayers().size();
            lines.add(m.get("debug.session", Messages.ph("id", s.shortId()), Messages.ph("game", s.gameId()),
                    Messages.ph("arena", s.arenaId()), Messages.ph("state", s.state().name()),
                    Messages.ph("elapsed", Ticks.formatClock(s.elapsedSeconds() * Ticks.PER_SECOND))));
            lines.add(m.get("debug.session-players", Messages.ph("participants", s.participants().size()),
                    Messages.ph("alive", alive), Messages.ph("spectators", Math.max(0, s.viewers().size() - alive)),
                    Messages.ph("queued", s.queued().size())));
            lines.add(m.get("debug.session-load", Messages.ph("tasks", s.tasks().activeCount()),
                    Messages.ph("entities", s.entities().count()), Messages.ph("entity_cap", s.entities().capacity()),
                    Messages.ph("entity_peak", s.entities().peak()), Messages.ph("blocks", s.blocks().modifiedCount())));
            lines.add(m.get("debug.session-timing",
                    Messages.ph("avg", String.format(Locale.ROOT, "%.3f", s.tickTimer().averageMillis())),
                    Messages.ph("max", String.format(Locale.ROOT, "%.3f", s.tickTimer().maxMillis())),
                    Messages.ph("particles", s.particleBudget().usedThisTick()),
                    Messages.ph("budget", s.particleBudget().perTick()),
                    Messages.ph("peak", s.particleBudget().peak()),
                    Messages.ph("denied", s.particleBudget().totalDenied()),
                    Messages.ph("seed", s.seed())));
        }
        lines.add(m.get("debug.services", Messages.ph("storage", core.storage().describe()),
                Messages.ph("journals", core.journal().size()), Messages.ph("rewards", core.rewards().describeProviders())));
        lines.add(m.get(scheduler.automaticEnabled() ? "debug.scheduler" : "debug.scheduler-off",
                Messages.ph("minutes", scheduler.minutesUntilNext()),
                Messages.ph("forced", scheduler.forcedNext() == null ? "none" : scheduler.forcedNext()),
                Messages.ph("history", String.join(", ", scheduler.history()))));
        for (Component line : lines) {
            sender.sendMessage(line);
        }
    }
}
