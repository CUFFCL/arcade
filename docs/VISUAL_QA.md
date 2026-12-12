# Visual QA with a real Minecraft client

Everything the server can check automatically is covered by the test suite (see [TESTING.md](TESTING.md)). What remains is how the arcade **looks, sounds and feels** on a real
Minecraft Java client. Nothing below has been verified by a person yet: every item is
**REQUIRES HUMAN VISUAL CHECK** until you tick it.

The `/minigame qa` tools exist so this takes minutes, not hours: each command plays one moment of one
game for you alone (intro, elimination, overtime, victory, effects comparison, Simon scripts), returns
you to where you were and checks that every temporary entity was cleaned up.

## Before you start

- A staging server with this build and an enabled arena for every game (`/minigame arena list`).
- Permission `arcade.qa` (operators have it). **Do not give it to players**; take it away
  from production staff with your permission plugin if you do not want QA on production.
- Optional: the resource pack (see [RESOURCE_PACK.md](RESOURCE_PACK.md)) with
  `resource-pack.enabled: true` in `sounds.yml` to judge Simon's voice and the stingers.
- QA previews are **visual only**: test sessions that never pay ArmorCoins, XP, tokens or crates and
  never record stats, wins or streaks. Nobody else can join them. Eliminations are shown but never
  applied.

## The fast route (about 30 minutes)

Stand somewhere safe on the main world, then:

```
/minigame qa                       [no action: a menu with every tool]
/minigame qa cinematic all         11 intros; [NEXT] [REPLAY] [REPORT ISSUE] [STOP] after each
/minigame qa elimination all       12 elimination effects
/minigame qa overtime all          12 overtime transitions
/minigame qa victory all           12 victory screens (reward screen marked "nothing was paid")
/minigame qa simon                 Simon Says screen (typewriter, command types, difficulties)
/minigame qa simon random          20 commands with debug lines; respond normally
/minigame qa effects hotpotato     LOW / NORMAL / HIGH with the same seed (repeat for any game)
/minigame qa sounds                sound tester per category
/minigame qa game corecollapse     play alone; red rings = the server's real hit band
/minigame qa entities              must say 0 after the previews
```

Click **[REPORT ISSUE]** (or `/minigame qa report <text>`) whenever something looks wrong: it saves
the game, preview, your position and your note to `plugins/Arcade/qa-reports.txt`.

Effects profile for previews: the **Effects LOW/NORMAL/HIGH** buttons in `/minigame qa`.

## What the server already verified (no need to re-check)

- Each preview ran on a real Paper 1.21.11 server, returned the admin with an identical own state
  and left **0** temporary entities (automated, headless client).
- Packets for titles, action bars, sounds and display entities are sent; per-player visibility
  hides arena visuals from non-participants.
- QA mode: no rewards, stats, streaks or wins; permission required; refused during a live match;
  QA sessions are not joinable.

Whether any of it **looks or sounds right** was not verified - that is this checklist.

## All games

For **every** game, using `cinematic`, `elimination`, `overtime`, `victory` and `effects`:

### Hot Potato
- [ ] everyone stands stacked on the one centre block during loading
- [ ] countdown 5-4-3-2-1 and GO readable
- [ ] radial launch at GO is smooth and nobody leaves the floor
- [ ] "YOU HAVE THE HOT POTATO!" appears at GO; the holder is instantly obvious (orange glow, potato above the head, TNT hat, potato in every slot)
- [ ] action bar fuse timer readable; tick sound speeds up but is not annoying
- [ ] pass: short orange streak from thrower to catcher, no spam
- [ ] elimination: explosion looks good, no terrain damage
- [ ] sudden death / overtime banner looks good
- [ ] victory: potatoes orbit the winner and pop
- [ ] LOW still shows the holder clearly; NORMAL good; HIGH not excessive

### Balley
- [ ] the ball visibly curves after its target, through walls; the target glows red, has the ▼ marker and sees INCOMING
- [ ] deflection: the ball swells briefly (punch), then a whoosh and it leaves towards the new target
- [ ] hits line up with where the ball is drawn (try deflecting late and early)
- [ ] elimination: impact and shockwave
- [ ] overtime faster balls readable
- [ ] victory: ball frozen above the winner
- [ ] LOW / NORMAL / HIGH

### Pulse Tiles
- [ ] FIND <colour> shows colour name and symbol
- [ ] floating zone labels readable
- [ ] tiles drop and come back cleanly
- [ ] Final Pulse blackout warning clear
- [ ] elimination, overtime, victory look good
- [ ] LOW / NORMAL / HIGH

### Hexfall
- [ ] tiles crack and fall under your feet with a clear warning
- [ ] layers readable from above
- [ ] double jump and safe platform feel right
- [ ] meltdown (overtime) clear
- [ ] elimination, victory look good
- [ ] LOW / NORMAL / HIGH

### Beacon Blitz
- [ ] active beacon (beam, ring, label) visible from anywhere
- [ ] CONTESTED state obvious
- [ ] relocation warning before the move
- [ ] golden beacon (overtime) distinct and its capture progress readable
- [ ] victory looks good
- [ ] LOW / NORMAL / HIGH

### Core Collapse
- [ ] instability warning before every wave
- [ ] `/minigame qa game corecollapse`: the purple ring and the **red QA rings** move together; jumping over the purple ring is never a hit (a hit prints `[QA] would be eliminated`; nothing is applied in QA - `/minigame qa stop` ends the game)
- [ ] double / delayed / inward patterns are possible
- [ ] Critical Meltdown (overtime) looks different
- [ ] elimination, victory (beam) look good
- [ ] LOW / NORMAL / HIGH

### Meteor Panic
- [ ] red ground marker and 3-2-1 countdown appear before every meteor
- [ ] the meteor lands exactly when the countdown hits zero - never after the hit
- [ ] impact is dramatic without an FPS drop
- [ ] extinction safe zones (overtime) obvious
- [ ] elimination, victory look good
- [ ] LOW / NORMAL / HIGH

### Simon Says
See the Simon Says section below, plus:
- [ ] Simon's head and light ring look good in the intro
- [ ] elimination: red lights, deep fail sound, red collapse
- [ ] victory: YOU WIN and gold lights

### Void Gaze
- [ ] the eye clearly opens, looks in a direction, is dangerous, and closes
- [ ] cone edges on the floor show the danger area
- [ ] you glow red while visible
- [ ] when caught: ELIMINATED with "THE EYE SAW YOU", not covering the screen for long
- [ ] final gaze (overtime) sweeping eye readable
- [ ] LOW / NORMAL / HIGH

### Rift Run
- [ ] prompt (ENTER / AVOID / OR / DO NOT ENTER) readable
- [ ] rift colours and symbols distinguishable; fake rifts look different
- [ ] moving rifts settle before the deadline
- [ ] elimination: void pull looks good
- [ ] Rift Overload (overtime) readable
- [ ] LOW / NORMAL / HIGH

### Time Bomb
- [ ] personal timer in the action bar is readable at a glance
- [ ] urgency (faster ticks, red timer) only near zero, never every tick
- [ ] fragments visible and collecting them is clear
- [ ] stealing feedback clear, no chat spam
- [ ] elimination at 00:00 looks good
- [ ] Time is collapsing (overtime) readable
- [ ] LOW / NORMAL / HIGH

## Simon Says

`/minigame qa simon` (or the commands in brackets):

- [ ] Intro (`simon intro`)
- [ ] typing feels like S, SI, SIM, SIMO, SIMON, SIMON S ... SIMON SAYS..., then the command - quick, not slow
- [ ] spacing right, title readable, the command in the subtitle readable; long commands fit
- [ ] voice: "Simon says" plays while the prefix types; the command word plays when the command appears (not noticeably late)
- [ ] Basic, Fake, Fast, Compound, Memory, Color commands (`simon basic` ... `simon color`)
- [ ] fakes are believable (SIMON SAID, SIMON WANTS YOU TO, PLEASE, SIMON SAY in difficulty 4)
- [ ] Final Round (`simon final`), Wrong Answer (`simon wrong`), Victory (`simon victory`)
- [ ] Difficulty 1 to 4 (`simon difficulty-1` ...) visibly get faster and trickier
- [ ] Random 20 (`simon random`): the `[QA]` lines (challenge, difficulty, type, expected, deadline, real/fake) match what you see - and never appear in a real match

## Cinematics

- [ ] every intro (`cinematic all`) is 5-8 seconds, smooth, and worth watching once
- [ ] skip (click and double sneak) works; leaving players do not block the vote
- [ ] after the intro: you stand on your spawn, not floating, not invisible, not stuck to the camera, no anti-fly kick

## Effects LOW / NORMAL / HIGH

- [ ] `/minigame qa effects <game>` then LOW, NORMAL, HIGH replays the same moments with the same seed
- [ ] LOW keeps every gameplay cue (markers, rings, glows, titles)
- [ ] HIGH looks better but never floods the screen; no FPS drop on a weak PC

## Resource pack and audio

- [ ] `/minigame qa sounds`: every category plays; the chat line says whether the pack sound or the vanilla fallback played
- [ ] pack loads; Simon's voice lines sound deep and clear; subtitles show (Options > Accessibility)
- [ ] without the pack every cue has a sensible vanilla fallback
- [ ] volume balance: voice vs stingers vs game sounds

## UI and chat

- [ ] `/minigames` menu, stats and settings look right; items cannot be taken
- [ ] invitation, queue boss bar, results screen readable; no chat spam during matches
- [ ] symbols render: 🏆 ⚡ ☄ 👁 🔥 🔔 ⏱ ⚠ ☠ and the colour symbols ◆ ● ▲ ★ ✦ ■ ✚ ❖
  - if any shows as a box: change it under `symbols:` in `messages.yml`, or set
    `symbol-style: text` to use `[WIN]`, `[!]`, `[METEOR]` ... everywhere, then `/minigame reload`

## 150 ms ping

Play a few rounds with ~150 ms latency (a remote staging server, or a local latency tool):

- [ ] Balley deflections still feel fair
- [ ] Core Collapse jumps are judged like they look
- [ ] Simon's stillness and timing commands are fair
- [ ] Hot Potato passes register when you hit

## After the session

- [ ] `/minigame qa entities` shows 0
- [ ] send `plugins/Arcade/qa-reports.txt` with the issues you found
