# Manual QA checklist

The automated tests are described in [TESTING.md](TESTING.md). They run on a mocked server and cannot see or
hear anything; this list covers what a person on a real client has to check. For looks and sound, use the
step-by-step guide in [VISUAL_QA.md](VISUAL_QA.md).

Run on a staging copy of the production server with at least three real clients (one with ~150 ms ping if
possible). Tick every box before a release.

## Setup

- [ ] Fresh install: default files are created, console shows no config warnings, storage `sqlite`.
- [ ] `/minigame debug` works for staff and is denied for players.
- [ ] Every game has a validated, enabled arena (`/minigame arena list`).
- [ ] Wand: corners, sneak + right click, outlines, undo, back, cancel work; invalid steps explain
      what is missing; SAVE & ENABLE is refused while anything fails.
- [ ] Clone an arena with `here` to another position; validate; enable.
- [ ] Delete requires `confirm`; arenas in use cannot be edited or deleted.

## Joining and returning

- [ ] Invitation appears with game, rewards, [ CLICK TO JOIN ] and a hover with duration/players.
- [ ] Clicking joins; spam-clicking does not double-join; `/join` while queued says already queued.
- [ ] Queue boss bar counts down; reminders at 15 s and 5 s.
- [ ] Joining while falling, burning, gliding, riding or dead is refused with a reason.
- [ ] Inside a base with a full inventory, armour, off-hand item, XP levels, low health, potion
      effects, creative/survival mode and flight enabled: join, play, finish. Returned to the exact
      block and facing with every item, effect and stat unchanged.
- [ ] `/minigame leave` while queued; while playing (forfeit, returned immediately, no rewards).
- [ ] Commands other than the whitelist are blocked in the arena; `/msg` works.
- [ ] `/spawn`, `/home` or a staff `/tp` during a match: player forfeits and keeps the destination
      with own state restored (policy LEAVE_MATCH); with CANCEL the teleport is refused.

## Edge cases

- [ ] Not enough players: timer extends once ("Need 1 more player!"), then cancels cleanly.
- [ ] Disconnect while queued, during loading, during the cinematic, while alive, while spectating.
- [ ] Reconnect before the match ends and after it ended: returned home, nothing duplicated.
- [ ] Kill the server process mid-match; restart; rejoin: inventory and position restored, the
      arena's blocks (Pulse Tiles, Hexfall) restored on startup.
- [ ] `/stop` mid-match: everyone returned before the server stops.
- [ ] Disable the plugin with a plugin manager mid-match: warning logged, everyone returned.
- [ ] `/minigame stop` mid-match: everyone returned, no rewards.
- [ ] `/kill` a participant: no drops, respawns in the arena as spectator, restored after the match.
- [ ] Arena world unloaded: the arena is reported invalid and is not scheduled.
- [ ] Database down (wrong MySQL password): server starts, severe warning, games still work.
- [ ] Vault missing: warning; currency rewards skipped; other rewards delivered.

## Match flow

- [ ] Loading progress bar; never waits more than 10 s (`loading-max-seconds`); starts as soon as everyone is ready.
- [ ] The intro plays in every match, is skippable by click, double sneak and `/minigame skip`; the skip bar shows
      votes out of the required half of the players, and reaching it skips for everyone. No movement or damage
      exploit during the intro.
- [ ] Countdown 5-4-3-2-1, game name, GO; movement unlocks exactly on GO.
- [ ] Overtime banner and behaviour for every game (`/minigame overtime` to test quickly).
- [ ] Victory: 🏆 VICTORY 🏆, winner name, top 3, players, duration, personal rewards and streak;
      players return after about 6 s.
- [ ] Matches end within 5 minutes.
- [ ] Spectators: spectator mode, cannot interact or block anything, NEXT/PREV/FREE CAM work,
      kept near the arena, cannot teleport to players outside a match via the spectator menu. A spectator
      riding another player's camera is released (not carried along) when that player leaves or
      the match ends, and no new camera can start while players are being sent home.

## Effects

- [ ] LOW: far fewer particles, every gameplay cue still readable (warnings, markers, rings, glows).
- [ ] NORMAL and HIGH look right; `/minigame debug` shows particle denials only on HIGH-heavy scenes.
- [ ] Sounds toggle: cosmetic sounds off, critical cues still audible.
- [ ] Other players near an arena see no arcade visuals (when the server supports per-player visibility).

## Lobby sizes

- [ ] 3 players, 10–15 players and the largest lobby you can gather: smooth TPS, `/minigame debug`
      tick times well below 1 ms per session.

## Games

For each game: intro, normal rounds, elimination effect, overtime, victory animation, staff stop,
disconnect, last player standing.

- [ ] **Hot Potato** – stacked start, controlled launch inside the arena, potato visuals, passing,
      no instant pass-back, explosions, extra potatoes in larger lobbies, sudden death at two.
- [ ] **Balley** – 3-2-1 DEFLECT!, INCOMING warning, the ball curves after its target through walls, deflection timing feels fair at ~150 ms,
      whiff lockout, second ball, overtime speed.
- [ ] **Pulse Tiles** – FIND colour with name and symbol, shuffle, drops and restores, final pulse
      blackout warning, tiles restored after the match.
- [ ] **Hexfall** – cracking under feet, layers, double jump, safe platform, meltdown, floor restored.
- [ ] **Beacon Blitz** – scoring alone, CONTESTED, relocation warning, golden beacon capture resets
      on contest.
- [ ] **Core Collapse** – instability warning, rings match the hit detection, jumps clear waves,
      double/inward/staggered patterns, meltdown.
- [ ] **Meteor Panic** – markers and countdowns, impacts, lingering craters, extinction safe zones.
- [ ] **Simon Says** – typed commands, voice (fallback and pack), decoys, strikes 1/2, mercy rule,
      bell/green/sound cues, memory, marked zones, final round, YOU WIN.
- [ ] **Void Gaze** – opening warning, red glow when visible, cover works, double gaze, final gaze.
- [ ] **Rift Run** – prompts, AVOID/OR/DO NOT ENTER later, moving rifts settle before the deadline,
      decoy rifts, void fall.
- [ ] **Time Bomb** – personal timer, fragments, stealing with cooldowns, hazards, collapse, frozen
      clocks at victory.

## Rewards and stats

- [ ] Participation, placements 1–3, winner bonus, small-lobby halving, no rewards under 3 players.
- [ ] Each reward arrives exactly once (check balances), also after a reconnect during the victory
      screen.
- [ ] Streak bonus and mystery reward at 4.
- [ ] `/minigames` menu: current/next event, stats, per-game stats, streak, tokens, settings persist
      after relog and restart.
- [ ] PlaceholderAPI placeholders resolve.

## Resource pack

- [ ] Without the pack: vanilla sounds everywhere.
- [ ] With the pack and `resource-pack.enabled: true`: Simon voice lines play in order, stingers,
      countdown and victory sounds.
