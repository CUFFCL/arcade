# Human playtest checklist

For a session with real players on real clients. The automated tests and the headless bot runs
cannot see or hear anything; this list is what they cannot check. Tick what you saw, write down
what felt wrong (one line is enough), and capture a clip whenever something looks off.

**Before you start**

- [ ] Server on the current build, resource pack served (`resource-pack` and `resource-pack-sha1` in
      `server.properties`, see [RESOURCE_PACK.md](RESOURCE_PACK.md)).
- [ ] At least one tester on LOW, one on NORMAL, one on HIGH effects (`/minigame effects <low|normal|high>`).
- [ ] At least one tester **without** the resource pack (decline it) to hear the vanilla fallbacks.
- [ ] Everyone with the pack: the pack screen showed and was accepted (the server list entry must have
      Server Resource Packs on Enabled or Prompt). An old pack? The description under the pack in
      Options → Resource Packs ends with a short id; it must match the one in RESOURCE_PACK.md.
- [ ] Someone records video with game audio (OBS or similar); note the time of anything odd.
- [ ] Rehearse a game alone first: `/minigame qa full <game>` plays loading, intro, countdown, the
      game, overtime and the victory with nothing paid or recorded.
- [ ] Report problems in game with `/minigame qa report <what looks wrong>` (writes a line with the
      game, time and position into `plugins/Arcade/qa-reports.txt`).

## Global checks (every match)

| | Check |
|---|---|
| [ ] | **Loading sync**: "Loading Players: X/Y" at the top fills up as each client gets the arena; once everyone is in it turns green and disappears when the intro starts. Everyone's intro starts at the same moment, never while someone still has the loading screen (at most 10 s). |
| [ ] | **Skip**: the "Skip Intro: X/Y" bar under it counts votes (sneak twice, the chat button or `/minigame skip`). With half the players voting (rounded up) the intro ends with "CINEMATIC SKIPPED"; with fewer it keeps playing. No flicker, no second copy of either bar, no chat spam. |
| [ ] | **Countdown**: the number changes 5..1, the instruction line under it stays put for all five seconds, the game name card shows, then GO. The instruction is short and says what to do ("Jump LOW • Sneak HIGH", "Deflect TNT • Aim at players", "Keep moving • Floors collapse", "Only obey SIMON SAYS", "Hit players to pass the potato"), and is readable on your GUI scale (it is also in the bar at the top). |
| [ ] | **Return home**: after the victory everyone is back exactly where they were, same inventory, armour, XP, health, food, effects, game mode and flight. |
| [ ] | **Inventory**: no game item (potato, push stick, compass...) is left in anyone's inventory, nothing can be dropped or moved into a chest during a game. |
| [ ] | **Spectating**: eliminated players fly as spectators, see the rest of the match and cannot touch anything. |
| [ ] | **Disconnect / reconnect**: leave during the intro, during play and on the victory screen; rejoin. You come back in their own world with your own items; nobody else's match breaks. |
| [ ] | **Sounds**: nothing stacks into a wall of noise; warnings are always audible over decoration; Simon is never talked over. |
| [ ] | **Resource pack**: custom sounds play with the pack; without it every cue still has a vanilla sound. |
| [ ] | **LOW / NORMAL / HIGH**: LOW still shows every warning, marker and bar; HIGH adds decoration only. Note FPS drops (F3) and where they happen. |
| [ ] | **Stutter**: any rubber banding, a camera jump, "moved too quickly" or a kick message. Note the game and the moment. |

## Per game

For each game, note: **intro clear?** (could a new player explain the rule after it), **sound**,
**animation**, **gameplay clear?**, **bugs**, **balance** (too easy / too hard / too long),
**stutter**. The "watch for" lines are the parts that changed most recently.

### Hot Potato (intro ~7.8 s)
- [ ] Intro: the pass is obvious (holder hits a player, the potato moves over), the explosion lands on the holder.
- [ ] Watch for: the potato timer is readable; the launch after a hit feels fair.
- Notes:

### Balley (intro ~8.0 s)
- [ ] Intro: the over-the-shoulder deflect reads as "hit it and it goes after whoever you aim at".
- [ ] Watch for: the ball curves after its target and passes through walls; it never bounces, sticks or disappears.
- [ ] Balance (a person's call): does a chase end quickly enough without feeling unavoidable? Settings: `turn-rate`,
      `turn-rate-ramp`, `reaction-ticks`, `impact-distance`.
- [ ] Target obvious? The red ▼ over the chased player, the ring at their feet on each new chase, the action bar arrow and
      the warning sound. The big "INCOMING" only shows once, as a subtitle.
- [ ] After someone is blasted, the new ball starts slow again (watch the speed in the sidebar).
- Notes:

### Pulse Tiles (intro ~9.6 s)
- [ ] Intro: the called colour, the tiles dropping and the PUSH item are all understood.
- [ ] Watch for: PUSH knockback strength, its 30 s cooldown, no way to keep the item.
- Notes:

### Hexfall (intro ~9.5 s)
- [ ] Watch for: tiles go CRACK → FLASH → FADE (red, see-through, still solid) → DROP, with block cracks getting heavier at each stage. You can still stand on a fading tile; it never looks like a different tile from the one that drops. Restored floors show no stale tile or cracks.
- [ ] **Spam SPACE**: hold W + sprint and hammer SPACE across the floor. Every tile you land on must crack and drop, and you must fall once the floor under you is gone. You may get one extra hop on a tile that just dropped if your ping is high; never more.
- [ ] Double jump works once; nothing else lets you fly or glide.
- Notes:

### Beacon Blitz (intro ~7.9 s)
- [ ] Intro: capture, scoring and shared scoring are clear.
- [ ] Watch for: shared zones split points fairly; the score sparkle shows over your own head.
- Notes:

### Core Collapse (intro ~7.5 s)
- [ ] Intro: two waves; jumping one, getting launched by the other.
- [ ] Watch for: the moment to jump matches the ring reaching your feet.
- Notes:

### Meteor Panic (intro ~7.8 s)
- [ ] Intro: the meteor is visible high up, falls onto its marked spot, the mannequin escapes.
- [ ] Watch for: rocks fall smoothly (no teleporting), the fire trail ends at the rock, the impact lands exactly when the marker says, the shockwave goes outward. In big waves rocks appear one after another; the impact timing must still match the markers.
- Notes:

### Simon Says (intro ~13.5 s)
Simon's narrator has only been checked at packet level (the right clips reach a client that loaded
the pack, in order, at full volume, never overlapping) and by machine speech recognition. **Nobody
has listened to it in game yet**: this section is the first real check.

- [ ] **Before the match**: run `/minigame qa simon voice all` with the pack. You hear Simon's deep
      voice, not a note block or a guardian groan. Chat says "you hear the pack's voice" next to each
      line. Repeat as a tester who declined the pack: chat says "vanilla fallback", and when that tester
      joins a match they get one line saying how to turn the pack on.
- [ ] **Heard at all?** Every tester with the pack hears Simon in the match, wherever they stand
      (edge of the arena, behind Simon, looking away).
- [ ] **The right sentence?** What Simon says is exactly the command on screen, word for word, with
      every fake spoken as written: "Limon says jump", "Simon said freeze", "Captain Simon says look up".
      The digit look-alikes (S1MON, SIM0N) are the one exception: those commands are spoken without the
      prefix, so hearing "Simon says" always means a real command. Note any mismatch with the time.
- [ ] **In sync?** The text types along with the voice and the timer only starts after the last word.
      Nobody has to act before Simon has finished speaking.
- [ ] **Overlap?** Simon never talks over himself; "Wrong." and "Eliminated." wait for the command to
      finish; decoration sounds dip while he speaks.
- [ ] **Clear?** Every line understandable on the first hearing, at normal game volume. Write down any
      word that was hard to make out (the machine check had trouble with "Ximon", "Look down", "Good").
- [ ] **Voice**: creepy host, not comedic, not too slow. This is local speech synthesis
      ([SIMON_VOICE.md](SIMON_VOICE.md)); note if it should be replaced with a recorded voice.
- [ ] Intro: "LET THE GAMES BEGIN", one real command obeyed, one fake ignored, the instruction card.
- [ ] FREEZE fair? Walk or sprint, then stop when you read FREEZE: you must pass. Keep walking: you
      must fail. Turning your head is fine. Landing from a jump just before FREEZE is fine.
- [ ] Fakes: EASY obvious (LIMON SAYS, PLEASE...), NORMAL close (SIMON SAID...), HARD look-alikes
      (S1MON SAYS, CAPTAIN SIMON SAYS...). Real and fake look the same; only the words tell.
- [ ] Difficulty: "SIMON • HARD" style line always visible; "NEXT: NIGHTMARE" shown before a change
      and spoken; each grade feels harder (more compound, fake and memory commands), not just faster.
      FINAL ROUND and YOU WIN land.
- Notes:

### Void Gaze (intro ~9.8 s)
- [ ] Intro: the Eye opens, a player is taken in the open, another hides, cover cracks.
- [ ] Watch for: camping within 5 blocks: 5 s is fine, then the cover trembles (1.5 s), "COVER BREAKING x.xs" (1.5 s) with a big "MOVE!" in the last second, then it vanishes for 6 s. Was there enough warning?
- Notes:

### Rift Run (intro ~8.2 s)
- [ ] Intro: the prompt, the correct rift, a player pulled in by the wrong one.
- Notes:

### Time Bomb (intro ~7.7 s)
- [ ] Intro: a fragment appears, a mannequin picks it up and its clock gains time.
- [ ] Watch for: your clock is always visible, fragment count feels right for the lobby size.
- Notes:

## Useful screenshots / clips

- The first second of each intro (sync) and the last two (instruction card → countdown).
- Any camera that clips into a block, turns fast, or frames the example from too far away.
- Mannequins that float, sink, face the wrong way or stay behind after the intro or a skip.
- Any Balley chase or hit that looked wrong (clip with F3 if possible).
- The HUD at your GUI scale during loading, skip voting and the countdown.
