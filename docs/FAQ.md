# FAQ

## General

**Which versions does it run on?**
Paper 1.21.11 with Java 21. Other versions are not tested.

**Does it work on Spigot or Purpur?**
It is built for Paper and uses Paper-only events. Spigot does not work. Purpur is not tested.

**Do I need other plugins?**
No. Vault and PlaceholderAPI are optional.

**Can I use `/reload`?**
No. Use `/minigame reload` for config, and restart for a new jar.

## Players

**Can players lose items?**
Their state is saved to disk before anything changes, and restored afterwards, also after a disconnect or crash.

**What happens if someone disconnects mid-match?**
They forfeit. Their state is restored straight away and they are back home when they next join.

**Can someone use an event to escape a fight?**
The join rules are checked twice, when joining and when the queue closes. Falling, burning and being in lava count. A combat-tag plugin can
refuse them too, through the API. See [Admin guide](ADMIN_GUIDE.md#public-api).

**Do players need the resource pack?**
No. Without it they hear normal Minecraft sounds and see every cue. Only Simon's voice needs the pack.

## Arenas

**How many arenas do I need?**
One per game you want to play. More sizes and more maps are optional.

**Can I have only a MEDIUM map?**
Yes. By default it is used for every player count it can hold, also below its minimum.

**What if more players join than the largest arena holds?**
The queue is full at that number, and the rest are told.

**Can two games use the same map?**
Each arena belongs to one game. You can register two arenas over the same blocks, but they will never run at the same time.

**Does the plugin build or change my map?**
It does not build. Pulse Tiles and Hexfall remove blocks during a match, only in the regions you recorded, and restore them afterwards. Void Gaze can
remove cover blocks in the same way.

**Do I have to set spawn points?**
Only if the game asks. Otherwise players are placed on a ring around the centre.

**Why is my old arena size `ANY`?**
It was made before sizes existed. It works as it did. Give it a size when you want: `/minigame arena size <arena> medium`.

**Is my map too big for a size?**
Size is only a label for player counts. Set the real range with `/minigame arena capacity <arena> <min> <max>`.

**How does the plugin know which map is best?**
It uses the size and capacity you set, and your weights. It does not measure the map. `/minigame arena preview` shows its reasoning.

## Running events

**Can two events run at once?**
Yes, with `session.max-concurrent` above 1 and enough arenas whose regions do not overlap.

**Can I choose the next game?**
`/minigame schedule <game>`.

**Can I choose the next map?**
`/minigame arena select <game> <arena>`.

**Why did the event cancel?**
Too few players joined. Each game has its `min-players`, and the queue extends once first.

**Do test sessions pay rewards?**
No. `/minigame setup test` and `/minigame qa` pay and record nothing.

**Why no rewards for a two-player match?**
`min-participants` in `rewards.yml` is 3, against farming.

**How do I end a stuck match?**
`/minigame stop`. See [Admin guide](ADMIN_GUIDE.md#resetting-a-stuck-event).

## Performance

**Does it slow the server when no event runs?**
Almost nothing runs then: a check once a second, and a quick lookup in the player listeners.

**How many players can it handle?**
Automated tests on a local server ran 50 bots at 20 TPS. Your hardware, the map and other plugins decide the real limit.
