# Skript and plugin integration

Arcade does not need Skript. When Skript is installed, scripts can react to the arcade and receive Reward Studio
actions. Other plugins use the Java API in the same way.

There are three ways, from simplest to most flexible.

## 1. Reward actions through a command (plain Skript, no addons)

In the Reward Studio, add a reward of the type **Custom action / script hook** and give it an action id, for example
`vip_crate`. When a player earns it, the arcade runs this command from the console:

```text
arcadehook <action> <player> <uuid> <game> <match> <place> <test|live> [key=value ...]
```

A script defines that command. A complete, working example is in
[`skript/arcade-rewards.sk`](../skript/arcade-rewards.sk): copy it to `plugins/Skript/scripts/` and run `/sk reload arcade-rewards`.
It shows a custom reward (a crate key), a server announcement, a statistic kept by Skript, a parameter from the studio,
and handing a win to another plugin.

The smallest version:

```text
command /arcadehook <text> <text> <text> <text> <text> <integer> <text> [<text>]:
    executable by: console
    trigger:
        if arg-1 is "announce_win":
            broadcast "&6%arg-2% &ewon &6%arg-4%&e!"
```

The arcade counts the reward as delivered only when the command exists and finishes. If nothing handles the action, the
reward is recorded as failed and retried later, never silently lost.

**Parameters.** In the editor, *Parameters* adds `key=value` pairs (letters, digits and `_ . : -` only). They arrive as the
last argument, for example `tier=gold`.

**Test.** The editor's **Test** button sends the action with `test` instead of `live`, as the staff member. A script can
show something and grant nothing.

**The command's name** is `arcadehook` unless `skript-bridge-command` in `reward-studio.yml` says otherwise.

## 2. Listening to arcade events (Skript with the skript-reflect addon, or any plugin)

Every arcade event is a normal Bukkit event, fired on the main thread. With the skript-reflect addon a script can listen to
them; an example is in [`skript/arcade-events-reflect.sk`](../skript/arcade-events-reflect.sk).

| Event (`com.cuffcl.arcade.api.event.`) | When | Useful methods |
|---|---|---|
| `ArcadeInviteEvent` | An event is announced (the queue opens). Cancellable | `session()` |
| `ArcadeQueueJoinEvent` | Before a player joins a queue. Cancellable, with a reason | `player()`, `deny(Component)` |
| `ArcadeQueueLeaveEvent` | A player left the queue | `player()` |
| `ArcadeArenaSelectedEvent` | The queue closed and the arena is fixed | `arenaId()`, `players()`, `automatic()` |
| `ArcadeMatchStartEvent` | GO | `session()` |
| `ArcadeRoundStartEvent` | A round starts (Hot Potato, Pulse Tiles, Rift Run) | `round()` |
| `ArcadePlayerEliminatedEvent` | A player is out | see the class |
| `ArcadePlayerWinEvent` | The match has a winner | `winnerId()`, `winnerName()`, `players()` |
| `ArcadeMatchEndEvent` | The match closed: `COMPLETED`, `CANCELLED` or `ERROR` | `ranking()`, `outcome()` |
| `ArcadeStateChangeEvent` | Every state change of a match | see the class |
| `ArcadeRewardEvent.Earned` | A reward is about to be paid. Cancellable | `playerId()`, `playerName()`, `gameId()`, `matchId()`, `slot()` |
| `ArcadeRewardEvent.Delivered` | A delivery attempt finished | the same, plus `result()`, `success()` |
| `ArcadeRewardActionEvent` | A Reward Studio custom action. Call `handled()` | `action()`, `params()`, `playerId()`, `playerName()`, `gameId()`, `matchId()`, `placement()`, `isTest()` |

Every session event has `session()`, with `id()`, `gameId()`, `gameDisplayName()`, `arenaId()`, `participants()` and more.

Cancelling `ArcadeRewardEvent.Earned` withholds that reward for good; it is written to the reward log as `WITHHELD`.

## 3. The Java API

```java
ArcadeApi api = Bukkit.getServicesManager().load(ArcadeApi.class);
api.registerRewardAction("vip_crate", ctx -> {
    // ctx.playerId(), ctx.playerName(), ctx.gameId(), ctx.matchId(), ctx.placement(), ctx.params(), ctx.test()
    return crates.give(ctx.playerId(), "vip");   // false = failed, retried when the player joins
});
```

A registered action runs first; then the event fires; then the `arcadehook` command runs if a script defined it. Any of
the three counts.

## Calling the arcade from a script

Scripts use the arcade's commands from the console, for example:

```text
execute console command "minigame start hexfall"
execute console command "minigame stop"
```

See [Commands and permissions](COMMANDS_AND_PERMISSIONS.md). PlaceholderAPI placeholders (see the [README](../README.md))
can be read by any script that supports PlaceholderAPI.

## Safety

- A failing script, listener or plugin never stops a match: every call is caught and logged.
- Only staff with `arcade.rewards.commands` can create custom actions and commands.
- Nothing a player types reaches the command: player names are checked, game and match ids come from the arcade, and
  parameters are limited to safe characters.

## What was tested

The command bridge, the event and the Java API are tested with a stand-in `arcadehook` command, listener and handler in the
plugin's test suite: each received the exact arguments. Skript itself is not part of those tests, and was not installed on
the test server; the `.sk` files use standard Skript and skript-reflect syntax but have not been run by Skript here.
