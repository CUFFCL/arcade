# Game guide

Every game follows the same flow: invitation, queue, loading, intro, countdown, GO. Matches aim for 2 to 5 minutes, each game has an overtime that forces an end, and
`hard-cap-seconds` (300) ends a match in any case: survivors are then ranked by the game's tie-break. If the last players are eliminated on the same tick, the one with the best
tie-break survives, so a match always has a winner.

For each game: **Test it** means commands staff can use. `/minigame setup test <arena>` plays one arena alone, `/minigame qa full <game>` runs the whole flow with nothing paid.

Settings live in `games.yml` under `games.<id>.tuning`. A tick is 1/20 of a second. Numbers here are the defaults. Important warnings are always shown on screen, never by sound alone, and colours always
come with a name and a symbol (◆ RED, ● BLUE, ▲ GREEN, ★ YELLOW, ✦ PURPLE, ■ ORANGE, ✚ CYAN, ❖ WHITE).

Only the settings you are likely to change are listed. Every key is in `games.yml`.

---

## Hot Potato (`hot_potato`)

**Objective:** do not be holding a potato when the fuse runs out.

**How to win:** be the last player left.

**Controls:** hit a player to pass the potato. No damage is dealt.

**Special items:** the potato fills the holder's hotbar, and they wear TNT, glow gold and carry a potato above their head.

**Rules**
- Everyone starts on one block. At GO everyone is launched outward, and the launch measures the floor, so nobody is thrown off an edge.
- The first potatoes appear at GO. Passing is held back during the launch.
- The receiver cannot pass straight back for `anti-return-ticks` (25).
- At zero, holders explode and are out, and nearby players are knocked back a little. No blocks are damaged.

**Rounds and difficulty:** each round's fuse is `round-seconds-base` + `round-seconds-per-player` × players, between 8 and 16 seconds. Potato count grows with rounds and players, and never exceeds `max-holder-fraction` (34%).

**Overtime:** after 170 seconds: 6 second fuses and more potatoes. At two players, **sudden death**: one potato, 7 second fuse, shorter anti-return.

**Elimination:** holding at zero, or falling off.

**Arena:** a flat floor around the centre; see [checklist](ARENA_SETUP.md#hot-potato). Needs 3 players.

**Settings:** `round-seconds-base`, `players-per-potato`, `anti-return-ticks`, `launch-radius`.

**Test it:** `/minigame qa full hot_potato`. A real test needs 3 players.

## Balley (`balley`)

**Objective:** do not let the ball blow up on you.

**How to win:** be the last player left. The tie-break is deflections.

**Controls:** left click to hit the ball when it reaches you. Looking up or down makes no difference; the direction
you face decides who it chases next.

**Rules**
- The ball chases one player at a time, at chest height, with no gravity. The player it chases sees INCOMING, glows
  red and has a ▼ marker over their head that everyone sees; a ring at their feet shows each new chase.
- It turns towards its target by `turn-rate` radians a tick, more for every second of the same chase
  (`turn-rate-ramp`): running, circling and sudden turns only buy time. Only a hit gets rid of it.
- Blocks play no part: the ball flies straight through walls, floors and decoration and never bounces, stops or
  changes direction because of them. Players it is not chasing are not touched by it either.
- A hit sends it off along your aim, speeds it up by `speed-increase` (6.5%), to at most `max-speed`, and sets it
  chasing the player nearest your aim. You can only hit the ball that is chasing you, while it is within reach
  and in front of you.
- A newly chased player cannot be hit for `reaction-ticks` (10): time to see it coming.
- When it reaches its target, they get a short grace to still hit it (1 tick plus ping compensation, at most
  `max-grace-ticks`). Whoever is clear by then is chased on; whoever is still on it is blown up.
- If the chased player leaves or is out another way, the ball goes after someone else at once, at the same speed.
- Swinging too early locks you out for `whiff-lockout-ticks`.
- After a blast a new ball comes from the middle at `base-speed`.

**Rounds and difficulty:** a second ball after 75 seconds with at least 6 players. A big lobby keeps one extra ball for
every `players-per-extra-ball` (12) players. Two balls never chase the same player while someone else is free.

**Overtime:** after 150 seconds: faster balls that turn more sharply, and a second ball with 3 or more players.

**Elimination:** a blast, or falling off.

**Arena:** a flat floor; walls and decoration are fine. See [checklist](ARENA_SETUP.md#balley). Needs 3 players.

**Settings:** `base-speed`, `speed-increase`, `max-speed`, `turn-rate`, `turn-rate-ramp`, `reaction-ticks`,
`players-per-extra-ball`.

**Test it:** `/minigame qa full balley`. A real test needs 3 players.

## Pulse Tiles (`pulse_tiles`)

**Objective:** stand on the called colour when the time runs out.

**How to win:** be the last player left.

**Controls:** move. Hit a player, or right click towards one, with your rod to push them.

**Special items:** a **PUSH rod**: knocks a player about 4 blocks without damage, then cools down for `push-cooldown-seconds` (30).

**Rules**
- A colour is called (FIND ● BLUE), sometimes after a short shuffle. When the timer ends, every other colour drops away, and anyone not on the called colour is out.
- Tiles return after `drop-ticks`.

**Rounds and difficulty:** reveal time 5, 4, 3, 2, then 1.5 seconds, with two rounds per step.

**Overtime:** **Final Pulse**, after 150 seconds: only `final-colors` (2) stay, and the others turn black and fall for good after a 3 second warning. The reveal starts at 1.25 seconds and gets a little shorter every round, down to 0.75 seconds, so the overtime ends the match.

**Elimination:** on a wrong colour at the end of the timer, or falling.

**Arena:** at least 3 colours of tile regions, 8 recommended; see [checklist](ARENA_SETUP.md#pulse-tiles).

**Settings:** `reveal-seconds`, `shuffle`, `final-colors`, `push`, `push-cooldown-seconds`, `push-strength`.

**Test it:** `/minigame qa full pulse_tiles`, `/minigame setup test <arena>`.

## Hexfall (`hexfall`)

**Objective:** stay up while the floor falls away beneath you.

**How to win:** be the last player left. The tie-break is the highest layer reached.

**Controls:** move, and jump. Double-tap jump for a double jump. Right click with slot 2 for the platform.

**Power-ups:** one each by default: **Double Jump**, and **Safe Platform**, which restores the fallen 3×3 tiles of the nearest layer below you.

**Rules**
- Every tile a player touches goes solid, cracked, gone. It warns visibly first.
- Spamming jump does not help: tiles under a jumping player crack too.
- Blocks change only in the layers you recorded, and are all restored after the match.

**Rounds and difficulty:** the crack delay starts at 12 ticks and shrinks to 5 over 120 seconds.

**Overtime:** **Floor Meltdown**, after 160 seconds: 3 tick cracks and random cracking tiles.

**Elimination:** falling below the bottom of the arena.

**Arena:** at least one floor layer region; see [checklist](ARENA_SETUP.md#hexfall).

**Settings:** `crack-delay-start-ticks`, `crack-delay-min-ticks`, `double-jump-uses`, `restore-uses`.

**Test it:** `/minigame qa full hexfall`, `/minigame setup test <arena>`.

## Beacon Blitz (`beacon_blitz`)

**Objective:** score points by standing in the active beacon.

**How to win:** reach the target score first. In overtime, hold the golden beacon.

**Controls:** move. Hit a player for a small knockback, with a cooldown. No damage.

**Rules**
- One beacon is active at a time, with a beam, ring and label. It moves every 10 to 20 seconds, after a 3 second warning.
- The beacon pays per second, **split between everyone in it** (`contested-scores: true`). Set it to `false` and nobody scores while it is contested.
- Target score: 20 + 0.25 per player, at most 30.
- Nobody is eliminated. Falling off returns you to your own spawn.

**Overtime:** after 180 seconds a **golden beacon** appears, and normal scores freeze. The first to hold it alone for 5 seconds in a row wins. Contesting or leaving resets progress.

**Arena:** at least 3 beacon points; see [checklist](ARENA_SETUP.md#beacon-blitz).

**Settings:** `capture-radius`, `relocate-min-seconds`, `target-score-base`, `contested-scores`, `overtime-capture-seconds`.

**Test it:** `/minigame qa full beacon_blitz`, `/minigame setup test <arena>`.

## Core Collapse (`core_collapse`)

**Objective:** jump over every shockwave.

**How to win:** be the last player left.

**Controls:** jump.

**Rules**
- The core charges (CORE INSTABILITY), and releases rings. A ring hits a player whose feet are below `wave-height` when it reaches them.
- Standing too close to the core pushes you out.

**Rounds and difficulty:** patterns unlock over time: single, double, delayed double, inward, alternating, fake charge, staggered triple. Each is checked to be fair before it is used.

**Overtime:** **Critical Meltdown**, after 150 seconds: faster waves, closer together.

**Elimination:** hit by a ring, or falling off.

**Arena:** a round flat floor; see [checklist](ARENA_SETUP.md#core-collapse).

**Settings:** `wave-speed`, `wave-height`, `interval-start-seconds`, `interval-min-seconds`, `stage-two-seconds`.

**Test it:** `/minigame qa game core_collapse` draws the rings' hit-box; `/minigame qa full core_collapse`.

## Meteor Panic (`meteor_panic`)

**Objective:** get out of the red circles before the meteors land.

**How to win:** be the last player left.

**Controls:** move.

**Rules**
- Red circles grow while a countdown floats above them. Then a meteor falls and impacts. The spot stays dangerous for `linger-ticks`.
- Half the meteors aim near living players, so standing still is never safe.
- Fairness: strikes keep apart, cover at most `max-coverage` (45%) of the floor, and every circle can be walked out of in time.

**Rounds and difficulty:** 1-2 meteors early, 3-5 middle, 5-7 late, plus up to 2 in big lobbies. Floors larger than 25×25 get proportionally more.

**Overtime:** **Extinction Event**, after 160 seconds: the whole floor becomes deadly except a few green safe zones, fewer each wave. Each player can reach one in time.

**Elimination:** in a circle at impact, in its lingering zone, or outside a safe zone in overtime.

**Arena:** a flat floor; see [checklist](ARENA_SETUP.md#meteor-panic).

**Settings:** `radius-start`, `warning-start-ticks`, `warning-min-ticks`, `targeted-fraction`, `max-coverage`.

**Test it:** `/minigame qa full meteor_panic`, `/minigame setup test <arena>`.

## Simon Says (`simon_says`)

**Objective:** obey commands that start with exactly **SIMON SAYS**. Ignore everything else.

**How to win:** be the last player left, after strikes.

**Controls:** whatever Simon asks: jump, sneak, punch, right click, sprint, hotbar slots, look in a direction, stand still, move, go to a colour.

**Rules**
- Commands are typed out at the top of the screen and repeated in chat. With the resource pack, Simon speaks them. You never need the sound.
- Fake prefixes such as SIMON SAID, SALMON SAYS and PLEASE get more convincing. Ignoring a fake is correct.
- From HARD, Simon's real commands can be in red too, so colour tells you nothing.
- Every command is checked before use: it can be done, within the time, in this arena.
- Stopping counts as still: you get a short grace to stop when told to FREEZE. Your ping extends your time, within a limit.
- If every remaining player fails one command, nobody is punished, outside the final round.

**Rounds and difficulty:** phase 1 (0-35 s, mostly real and simple), phase 2 (more fakes, zones, two steps), phase 3 (memory and sequences), phase 4 (130 s and on, compound commands).

**Overtime:** **Simon's Final Round**, after 190 seconds: quickest, and sudden death.

**Elimination:** 2 strikes in phases 1 to 3, 1 from phase 4.

**Arena:** open space. Optional colour zones enable colour commands; see [checklist](ARENA_SETUP.md#simon-says).

**Settings:** `strikes-early`, `strikes-late`, `still-grace-ticks`, `mercy-when-everyone-fails`, `voice`.

**Test it:** `/minigame qa simon <mode>`, `/minigame qa simon voice all`, `/minigame qa full simon_says`. All commands: [Simon's commands](SIMON_COMMANDS.md).

## Void Gaze (`void_gaze`)

**Objective:** do not be seen when the Eye is open.

**How to win:** be the last player left.

**Controls:** move.

**Rules**
- THE EYE IS OPENING: a heartbeat speeds up, the cone's edges are drawn on the floor, and players it can see glow red. Fully open, anyone in its line of sight is out.
- You are seen when you are inside its cone and your head or chest is visible.
- **No camping:** stay within `camp-radius` (5) of one spot for `camp-ticks` (100) and the cover in front of you warns, cracks, turns see-through, and vanishes for `cover-gone-ticks`.

**Rounds and difficulty:** the first gazes are a fixed stare. Then the Eye glides around the arena between gazes, and sweeps while open, faster later. Warnings shorten over time.

**Overtime:** after 160 seconds a **second Eye** opens on the far side, and cover destroyed by camping stays gone, up to a limit.

**Elimination:** seen by an open Eye, or falling off.

**Arena:** an Eye position and plenty of cover; see [checklist](ARENA_SETUP.md#void-gaze).

**Settings:** `cone-degrees`, `idle-start-ticks`, `warning-start-ticks`, `camp-radius`, `camp-ticks`, `overtime-second-eye`.

**Test it:** `/minigame qa full void_gaze`, `/minigame setup test <arena>`.

## Rift Run (`rift_run`)

**Objective:** be in a safe rift when the time runs out.

**How to win:** be the last player left.

**Controls:** move. Read the prompt.

**Rules**
- Coloured rifts open on the rift slots, and a prompt says what to do: ENTER PURPLE, AVOID RED, ENTER BLUE OR GREEN, DO NOT ENTER YELLOW.
- Wrong place when time runs out: a void rift opens under you, and you are out.
- Grey ? ? ? decoys count as no colour.

**Rounds and difficulty:** more colours over time. From level 3 rifts move to other slots, settling before the deadline, and no two end on the same slot. On maps with far-apart slots, rounds are lengthened so the far rift can be reached.

**Overtime:** **Rift Overload**, after 160 seconds: the shortest timers.

**Elimination:** not in a safe rift at the deadline.

**Arena:** at least 4 rift slots; see [checklist](ARENA_SETUP.md#rift-run).

**Settings:** `rift-radius`, `time-multiplier`, `pause-ticks`, `move-settle-ticks`.

**Test it:** `/minigame qa full rift_run`, `/minigame setup test <arena>`.

## Time Bomb (`time_bomb`)

**Objective:** do not let your personal timer reach zero.

**How to win:** be the last player left. The tie-break is time left.

**Controls:** walk into clock fragments. Hit a player to steal time.

**Rules**
- You start with `start-seconds` (15), shown in the action bar, and it drains every tick. At zero you explode.
- Fragments give `fragment-seconds` (3), up to `max-seconds` (30). More fragments appear in bigger lobbies.
- A hit steals `steal-seconds` (1). Stealing moves time, with an attacker cooldown (3 s) and a per-pair cooldown (8 s), so teaming cannot create time.

**Rounds and difficulty:** faster drain, fragments that last less time, and red drain zones (2.5×) after 90 seconds.

**Overtime:** **Time is collapsing**, after 160 seconds: drain 2× rising to 3.5×.

**Elimination:** timer at zero, or falling off.

**Arena:** an open floor; see [checklist](ARENA_SETUP.md#time-bomb).

**Settings:** `start-seconds`, `fragment-seconds`, `steal-seconds`, `hazards-after-seconds`, `overtime-drain-max`.

**Test it:** `/minigame qa full time_bomb`, `/minigame setup test <arena>`.
