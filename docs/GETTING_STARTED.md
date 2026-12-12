# Getting started

The shortest path from nothing to a finished match. Each step links to the full guide if you get stuck.
Plan about 30 minutes, plus the time to build your map.

## What you need

- A Paper **1.21.11** server you can restart, running on **Java 21**.
- Operator rights, or the `arcade.*` permission.
- At least 3 players (or a second and third account) to play a real match with rewards. You can test
  alone with `/minigame setup test`.

## Checklist

### 1. Install

- [ ] Stop the server.
- [ ] Put `Arcade-<version>.jar` in `plugins/`. Remove any older Arcade jar.
- [ ] Start the server.
- [ ] Run `/minigame version`. You should see the version and build. ([Installation](INSTALLATION.md))

### 2. Configure

- [ ] Open `plugins/Arcade/config.yml`. Set `scheduler.enabled: false` while you set up, so no
      automatic event starts in the middle of your work.
- [ ] Run `/minigame reload`. ([Server configuration](SERVER_CONFIGURATION.md))
- [ ] Optional now, needed before you open to players: the resource pack, for Simon's voice and custom
      sounds. ([Resource pack](RESOURCE_PACK.md))

### 3. Create an arena

Start with Hot Potato: it needs no special regions.

- [ ] Build a flat floor at least 21 by 21 blocks, away from your normal world.
- [ ] Run `/minigame setup create hot_potato my_first_arena small`.
- [ ] Stand in the middle of the floor and click **[SET LOCATION]**.
- [ ] Left-click one corner and right-click the opposite corner with the wand, including some air above
      the floor and a few blocks below it. Click **[SAVE SELECTION]**.
- [ ] Stand where eliminated players should watch from and click **[SET LOCATION]**.

([Arena setup](ARENA_SETUP.md) has this for all 11 games.)

### 4. Validate

- [ ] Click **[FINISH]**. A checklist appears; every line must have a green tick.
- [ ] Fix anything red. Each line says what is wrong.
- [ ] Click **[SAVE & ENABLE]**.

### 5. Test alone

- [ ] Run `/minigame setup test my_first_arena`. You play a private match with no rewards or stats.
- [ ] Run `/minigame leave` to come back. Your items and position are restored.

### 6. Start a real game

- [ ] Run `/minigame arena preview hot_potato 4`. It should name your arena.
- [ ] Run `/minigame start hot_potato`.

### 7. Invite players

- [ ] Every online player sees an invitation with a **[ CLICK TO JOIN ]** button. They can also type `/join`.
- [ ] Hot Potato needs at least 3 players. The queue stays open for 30 seconds, then the arena is chosen
      for however many joined.

### 8. Finish the match

- [ ] Play until one player is left. The results screen shows the winner and rewards.
- [ ] After 6 seconds everyone is back exactly where they were, with the same items, health and game mode.
- [ ] Run `/minigame arena info my_first_arena`. It should say `free`.

## Next steps

- Set `scheduler.enabled: true` in `config.yml` and run `/minigame reload` for automatic events.
- Set up arenas for the other games. Only games with a working arena are scheduled.
- Add more maps: see [Smart arena system](SMART_ARENA_SYSTEM.md) for SMALL, MEDIUM and LARGE arenas.
- Share the [Player guide](PLAYER_GUIDE.md) with your players.
- Something wrong? See [Troubleshooting](TROUBLESHOOTING.md).
