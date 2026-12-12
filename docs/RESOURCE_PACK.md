# Sounds and the resource pack

## For server owners: set up the pack

The pack is optional. Without it, everyone hears normal Minecraft sounds and Simon has no voice. Everything important is also on screen.

### 1. Find the ZIP

Download `Arcade-ResourcePack.zip` from the same release as the plugin jar. To build it yourself: `python resourcepack/build_pack.py`, which writes
`build/resourcepack/Arcade-ResourcePack.zip` and prints its SHA-1.

### 2. Upload it

Upload the ZIP to a host that gives a **direct download link**, one that starts the download without a web page in between.
Pack hosts such as MC-Packs do this. A page with a "download" button does not work. Check by opening the link: your browser
should download a `.zip` at once.

### 3. Get its SHA-1

The SHA-1 is a fingerprint of the file. Minecraft uses it to know whether it already has this version.

```bash
sha1sum Arcade-ResourcePack.zip
```

On Windows: `certutil -hashfile Arcade-ResourcePack.zip SHA1`. Run this on the file you uploaded.

### 4. Set `server.properties`

Stop the server, and set these. This is an example with placeholders; use your own link and hash.

```properties
resource-pack=https://example.com/packs/Arcade-ResourcePack.zip
resource-pack-sha1=0123456789abcdef0123456789abcdef01234567
require-resource-pack=false
resource-pack-prompt=
```

`require-resource-pack=true` would kick players who decline. The arcade does not need that.

On a hosting panel, these settings may be in its resource pack or server properties page.

### 5. How Minecraft downloads it

When a player connects, the server sends the link and hash. The client asks the player, unless their server list entry says otherwise, downloads the file,
checks the hash and loads it. If it already has that hash, it uses its stored copy.

### 6. Check that it loaded

1. Restart and join. You should see the pack prompt.
2. Run `/minigame version`. The last pack line should end with `matches this build: yes`.
3. Under **Options → Resource Packs**, the pack's description ends with a short content id. It should match the `content` value in `/minigame version`.

### 7. Test the Simon narrator

```text
/minigame qa simon voice all
```

You should hear each line, with its name in chat. Or hear one line at a time with `/minigame qa simon voice next`.

### When a player refuses the pack

They can still play everything. They hear vanilla sounds, and they see Simon's commands typed on screen, without his voice. When they join a queue, they are
told once how to turn the pack on: in their server list entry, **Edit → Server Resource Packs → Enabled**.

### Updating the pack

Every new ZIP has a new hash. **If you upload a new ZIP and keep the old hash**, clients either refuse the file or keep using their old copy.

1. Rebuild or take the new ZIP.
2. Upload it.
3. Get the new SHA-1 of **that** file.
4. Update `resource-pack-sha1` (and `resource-pack`, if the link changed).
5. Restart.
6. Check `/minigame version`.

If the plugin's jar was built with a different pack, `/minigame version` says it does not match. That is a warning: use the ZIP that came with the jar.

## How the pack works

The arcade works without a resource pack: every sound has a vanilla fallback and every gameplay
cue is also shown as text or visuals (Simon's commands always appear on screen). The optional
**Arcade resource pack** in [`resourcepack/`](../resourcepack) adds a custom sound palette
for every game, Simon's voice and subtitles. Some vanilla sounds fit so well that they stay (see
[What stays vanilla](#what-stays-vanilla)).

Every sound id, its priority, custom sound and fallback: [SOUNDS.md](SOUNDS.md).

## Folder structure

```
resourcepack/
  pack.mcmeta                       pack format 75 (Minecraft 1.21.11)
  pack.png
  assets/arcade/
    sounds.json                     written by build_pack.py (never edit by hand)
    lang/en_us.json                 subtitles, written by build_pack.py
    sounds/
      global/                       invite, countdown, go, cinematic_start, overtime, victory,
                                    elimination, loading_done, return_home, final_phase
      hot_potato/  blast_ball/  pulse_tiles/  hexfall/  beacon_blitz/  core_collapse/
      meteor_panic/  simon_says/  void_gaze/  rift_run/  time_bomb/
  sound-index.json                  event -> length in ticks (bundled into the plugin jar)
  build_pack.py                     validate, write sounds.json, report, zip
  tools/generate_audio.py           regenerates the placeholder audio (optional)
  tools/sound_reference.py          writes docs/SOUNDS.md
  tools/test_build_pack.py          self-test of the builder
```

A file `sounds/<folder>/<name>.ogg` is the sound **`arcade:<folder>.<name>`**. Extra files named
`<name>__2.ogg`, `<name>__3.ogg` ... are random variants of the same sound.

## Adding a sound (no code needed)

1. **Convert to Ogg Vorbis, mono.** For example:
   `ffmpeg -i my_sound.wav -ac 1 -ar 48000 -c:a libvorbis -q:a 5 deflect.ogg`.
   Mono matters: Minecraft only plays mono sounds at a position (stereo plays "in your head").
2. **Put it in the game's folder**, lower-case name with `a-z 0-9 _`:
   `resourcepack/assets/arcade/sounds/simon_says/let_the_games_begin.ogg`.
   To replace a built-in sound, keep its file name; nothing else changes.
3. **Use it** for any sound id in `plugins/Arcade/sounds.yml`:

   ```yaml
   sounds:
     voice:
       let_the_games_begin:
         sound: arcade:simon_says.let_the_games_begin
         fallback: minecraft:entity.elder_guardian.ambient
   ```

   (Replacing a built-in file needs no sounds.yml change.)
4. **Rebuild the pack**: `python resourcepack/build_pack.py`. It checks every file and reference
   and refuses to build when something is wrong (see below).
5. **Serve the new zip**: upload `build/resourcepack/Arcade-ResourcePack.zip` and update
   `resource-pack` and `resource-pack-sha1` in `server.properties` (the SHA-1 is printed).
6. **Rebuild the plugin** (`./gradlew build`) when you added a new file, so it learns the new
   sound's length from `sound-index.json` (only matters for Simon's voice pacing), and run
   `/minigame reload` after changing `sounds.yml`.
7. **Test it**: `/minigame qa sounds` → the game's category → the sound → **PLAY CUSTOM**, or
   `/minigame qa sound voice.let_the_games_begin custom`.

## Building the pack

```
python resourcepack/build_pack.py              # validate, write sounds.json + subtitles + index, zip
python resourcepack/build_pack.py --check      # validate and report only
python resourcepack/build_pack.py --config plugins/Arcade/sounds.yml   # also check a server's file
```

Report:

```
Arcade Resource Pack Build

Custom sounds: 113 events (113 files)
Referenced:    113
Unused:        0
Missing:       0
Invalid:       0

build/resourcepack/Arcade-ResourcePack.zip (1082 KiB)
sha1 ...

BUILD SUCCESS
```

- **Invalid** (build fails): not an `.ogg`, not real Ogg Vorbis, stereo, empty or longer than 12 s,
  a name with capitals/spaces, or a file nested deeper than one folder.
- **Missing** (build fails): an `arcade:*` key used by the plugin's defaults, the bundled
  `sounds.yml` or `--config` files has no audio file.
- **Unused** (listed only): files nothing refers to.
- Earlier event names (`arcade.*`, `simon.*`, `potato.*`, `core.*`) stay in `sounds.json` as
  aliases, so a `sounds.yml` written for an earlier pack keeps working.

The zip is byte-for-byte reproducible. The tests `ResourcePackConsistencyTest` and
`ResourcePackStructureTest` fail the plugin build when the committed pack and the code disagree.

## Serving the pack and custom → fallback

`sounds.yml`:

```yaml
custom-sounds:
  enabled: true          # master switch for arcade:* sounds
  detection: AUTO        # AUTO / ALWAYS / NEVER
  assume-loaded-when-unknown: false
```

For each player and each sound the arcade decides:

1. custom sounds `enabled` and the cue has a custom sound, **and**
2. the player has the pack: with `AUTO`, their client reported the pack as loaded; `ALWAYS` assumes
   everyone has it; `NEVER` uses fallbacks only, **and**
3. the custom sound exists in the bundled pack index.

Otherwise that player hears the vanilla fallback, at the same moment. A player who **declines**
the pack, whose **download fails** or who has no pack therefore still hears every cue, and still
sees everything (titles, Simon's typed commands, markers). Players without a reported status count
as having the pack only with `assume-loaded-when-unknown: true` (useful when a proxy sends the
pack and hides the status). A server whose old `sounds.yml` had `resource-pack.enabled: true` keeps
working: that is read as `assume-loaded-when-unknown: true`.

A pack set in `server.properties` is offered while the client logs in, before there is a player. Paper
fires no resource-pack event for that answer but records it on the player; the arcade reads that
record, so players who loaded the pack at login get the custom sounds. If no pack is set in `server.properties` and detection
is `AUTO`, the plugin warns at startup.

### Updating the pack on a server

1. `python resourcepack/build_pack.py` writes `build/resourcepack/Arcade-ResourcePack.zip` and
   prints its **sha1**. The pack's description ends with a short content id (for example
   `• 22659cd8`) that changes whenever a sound changes, so you can see which version a client has
   (Options > Resource Packs > Server).
2. Upload the zip somewhere with a direct download link (a new file name per version avoids any
   cache along the way).
3. Set `resource-pack=<link>` **and** `resource-pack-sha1=<sha1>` in `server.properties` (or your
   host's resource pack setting), then restart. Clients compare the sha1: a new
   sha1 makes them download the new pack instead of using a cached old one. With an old sha1 or none,
   players can keep an old pack, and an old pack has no Simon voice lines at all.

## sounds.yml format

```yaml
sounds:
  blast:
    deflect:
      sound: arcade:blast_ball.deflect        # custom sound ("none" = vanilla only)
      fallback: minecraft:entity.player.attack.strong
      volume: 1.0                               # also the hearing distance: 16 blocks x volume
      pitch: 1.0                                # pitch of the custom sound
      fallback-pitch: 1.4
      enabled: true                             # false silences the cue
      priority: CRITICAL                        # CRITICAL / GAMEPLAY (= IMPORTANT) / AMBIENT / COSMETIC
      positional: true                          # play at the event's location, with distance
      variants: [arcade:blast_ball.deflect_b]  # picked at random with the main sound
      delay-ticks: 0
      duration-ticks: 12                        # pacing for voice lines (default: real clip length)
```

Every key is optional; anything not set keeps the built-in default. The earlier format still works:
there `sound` was the vanilla sound, `pack` the custom one, `pitch` the fallback pitch and
`critical: true` meant `priority: CRITICAL`. Invalid keys are reported in the console on load and
the default is kept.

### Priorities and effects settings

| Priority | LOW effects | NORMAL / HIGH | Player turned sounds off |
|---|---|---|---|
| CRITICAL (gameplay timing: countdown, Simon's voice, hazards) | plays | plays | plays |
| GAMEPLAY, also written IMPORTANT (feedback: hits, pickups, state changes) | plays | plays | silent |
| AMBIENT (room tone, drones, heartbeat) | silent | plays, ducked under critical cues | silent |
| COSMETIC (typing ticks, trembles, decoration) | silent | plays | silent |

### Mixing

Every sound goes through a per-player mixer, so a busy moment never turns into a wall of noise:

- the same cue plays at most once per player per tick, twice for a CRITICAL one (twenty meteor
  impacts on one tick are two impacts, not twenty); CRITICAL cues are otherwise never capped;
- at most 4 GAMEPLAY cues, 1 AMBIENT and 2 COSMETIC cues per player per tick; the rest are skipped;
- every CRITICAL cue ducks the mix: AMBIENT and COSMETIC cues are held back for its length (at
  least 6 ticks, at most 2 seconds) and ambience already playing is stopped, so nothing plays over
  Simon or a hazard warning;
- Simon's lines are queued on one channel: commands are always on time, announcements wait for
  the current line to finish, and feedback ("good", "wrong") is dropped rather than queued when it
  would have to wait more than 6 ticks. See [SIMON_VOICE.md](SIMON_VOICE.md).

The same three tiers apply to particles: LOW keeps every critical cue (markers, warnings, bars),
halves important feedback and drops most decoration.

### Performance rules

Sounds are sent per player, never broadcast to the world: positional sounds only reach players
within earshot (16 blocks x volume, at most 64), personal danger cues (Time Bomb clock, Balley
incoming, Void Gaze "exposed") only reach that player, and nothing loops every tick.

## Simon's voice

Everything Simon can say is one complete line in `sounds/simon_voice/` (139 lines: the real prefix
and every fake one, every command text, "then"/"and", and the announcements). The list is
`resourcepack/simon-voice-lines.json`, written from the plugin's `SimonVoiceLibrary`; the pack build
**fails** if a line is missing. A command plays its lines back to back — `SIMON SAYS LOOK DOWN AND
SNEAK` is `prefix_simon_says`, `cmd_look_down`, `word_and`, `cmd_sneak` — and a test checks for
thousands of generated commands that what Simon says is exactly what the screen shows. Look-alike
prefixes spelled with digits (S1MON SAYS) are a trick for the eye only and are not spoken.

Simon is the announcer: his voice plays at full volume where each player stands (not from his head,
which faded it out towards the arena's edge), never overlaps itself, and ducks ambience and
decoration. The text types in step with the lines (their real lengths come from `sound-index.json`),
and the response timer starts only after the last word plus a reaction buffer (10 ticks on EASY down
to 2 in the final round). Players without the pack hear a short vanilla tone on the same beat and
read the command.

Listen to every kind of line in game without a match: `/minigame qa simon voice` (then `next`,
`back`, `replay`, `all`, or a line name such as `cmd_jump`). Details and how to replace the voice:
[SIMON_VOICE.md](SIMON_VOICE.md).

The engine never uses real-time text-to-speech or a network service.

## Where the bundled audio comes from

All bundled audio is original and generated locally by `resourcepack/tools/generate_audio.py`:

- **Effects** are synthesised from scratch with numpy (sine/saw/noise generators, pitch sweeps,
  envelopes, filters, short echoes). No samples, nothing from other games or media.
- **Simon's voice** is rendered offline with the open Kokoro-82M speech model (Apache-2.0) and its
  "am_michael" voice, then processed with ffmpeg: a warm EQ with a little presence, a short room
  (longer for the big lines, which are also spoken slower), compression and loudness normalisation
  to -15 LUFS. The clips may be redistributed with the pack, including commercially; see
  [SIMON_VOICE.md](SIMON_VOICE.md#licence) for the licence chain. To use recorded lines instead,
  replace the files and keep their names.

The files are checked automatically (valid mono Ogg Vorbis, length limits, every Simon line present),
and the voice generator runs a machine listening check: Windows speech recognition, given every line
as a candidate, picks the right one for all 139 clips. That is a check for
clarity, not a human judgement: **listen in game** (`/minigame qa simon voice all`).

## What stays vanilla

Custom audio is used where it gives a game its identity: intros, hazards, defining mechanics,
victory, overtime, Simon's voice and big impacts. These stay vanilla on purpose because they already
fit: UI clicks and menu sounds, queue sounds, the loading tick, the countdown's game-name card,
beacon activation/relocation/point chimes, the Void Gaze heartbeat and "caught" sonic boom, Sky
Sweep's riptide/phantom bar sounds, Simon's typing ticks, bell and fail curse, teleport-like swaps and
Time Bomb's fragment chime and steal sound.
