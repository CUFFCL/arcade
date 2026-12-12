# Simon's voice

Simon speaks every command, real or fake, and the big moments of the game. Every line is one
pre-recorded clip in the resource pack; nothing is generated while the game runs.

## How it fits together

| Piece | Where |
|---|---|
| The lines (name → words) | `SimonVoiceLibrary` (plugin), exported to `resourcepack/simon-voice-lines.json` |
| The clips | `resourcepack/assets/arcade/sounds/simon_voice/<line>.ogg` |
| The sound ids | `voice.<line>` → `arcade:simon_voice.<line>` (`docs/SOUNDS.md`) |
| Clip lengths | `resourcepack/sound-index.json` (written by the pack build, bundled in the jar) |
| Review in game | `/minigame qa simon voice` (`next`, `back`, `replay`, `all`, or a line name) |

A command and its voice come from the same steps: `SIMON SAYS LOOK DOWN AND SNEAK` plays
`prefix_simon_says`, `cmd_look_down`, `word_and`, `cmd_sneak`. The generator's validator rejects any
command whose spoken words differ from its text, and `SimonVoiceLibraryTest` checks it for over ten
thousand generated commands. Fake prefixes are spoken as written ("Limon says jump", "Simon said
freeze", "Captain Simon says jump"); look-alikes spelled with digits (S1MON, SIM0N, S1M0N) are a trick
for the eye only and are not spoken, so hearing "Simon says" always means a real command.

Simon plays at full volume where each player stands, one line after another (never overlapping),
and ducks ambience and decorative sounds while he speaks. The text types in step with the voice and
the response timer starts only after the last word plus a reaction buffer. Players without the pack
hear a short vanilla tone instead and read the command; the timing is the same for everyone.

## The lines (139)

- **Prefixes (25):** `prefix_simon_says` and the fakes: please, limon says, ximon says, do this,
  command, simon say, simon said, simon wants you to, the command is, says simon, simon tells you to,
  simon thinks you should, captain simon says, mister simon says, salmon says, listen up, quick,
  simon asks you to, simon would say, simone says, simeon says, simon orders, simon stays, simon plays.
- **Commands (97):** every command text the game can show, with every colour and slot (`cmd_jump`,
  `cmd_jump_twice`, `cmd_stand_on_red`, `cmd_select_slot_3`, `cmd_sneak_until_the_bell`,
  `cmd_remember_blue`...). The full list with the words is `resourcepack/simon-voice-lines.json`.
- **Words (2):** `word_then`, `word_and`.
- **Announcements (15):** `let_the_games_begin`, `intro`, `get_ready`, `easy`, `normal`, `hard`,
  `nightmare`, `difficulty_increased`, `final_round`, `good`, `correct`, `wrong`, `too_slow`,
  `eliminated`, `you_win`. In the game: the intro line, the difficulty changes, "Wrong." for a
  strike, "Eliminated." for the player who is out, the final round and the winner. `correct`,
  `too_slow` and `get_ready` are in the library for the review and for future use; they are not
  played during a match (a "Correct." after every command would talk over the next one).

## The current recording

Generated offline by `python resourcepack/tools/generate_audio.py --voice` with the
[Kokoro-82M](https://huggingface.co/hexgrad/Kokoro-82M) speech model through
[kokoro-onnx](https://github.com/thewh1teagle/kokoro-onnx) 0.6.1, voice `am_michael` (US English, male),
speed 1.0 (0.9 for the big moments), then processed with ffmpeg: warm EQ with a little presence, a short
room (longer for the big lines), compression and loudness normalisation to about -15 LUFS. Mono Ogg
Vorbis, 48 kHz. Lines are 0.6-3.8 s; the game reads the real lengths from `sound-index.json`, so the
typing, the response timer and the duck follow the clips.

The generator also writes `resourcepack/simon-voice-report.txt`: Windows speech recognition, given all
139 lines as candidates, has to pick the right one for each clip. Currently 139/139. Five very short lines
needed per-line tuning to get there (`TUNING` in the generator: pacing, room or a pause, and for "Sprint"
the phonemes); their words are unchanged. That is a machine check for
clarity, **not** a human listening test.

To regenerate: `pip install kokoro-onnx==0.6.1`, download `kokoro-v1.0.onnx` and `voices-v1.0.bin`
from the kokoro-onnx release `model-files-v1.0`, set `KOKORO_MODEL` and `KOKORO_VOICES` to them, and
run the command above (Python with numpy, ffmpeg on `PATH`).

## Licence

The clips are original audio generated from the text in `simon-voice-lines.json`. They are covered by
this project's MIT licence, and may be redistributed and used commercially, as part of the pack or on
their own.

| Part | Licence | Source |
| --- | --- | --- |
| Kokoro-82M model weights and voices, including `am_michael` | Apache-2.0, which allows commercial use and redistribution and places no conditions on generated audio | <https://huggingface.co/hexgrad/Kokoro-82M> |
| kokoro-onnx (inference library) | MIT | <https://github.com/thewh1teagle/kokoro-onnx> |
| ONNX conversion of the model (`kokoro-v1.0.onnx`, `voices-v1.0.bin`) | released with kokoro-onnx; converted from the Apache-2.0 weights | release `model-files-v1.0` |
| phonemizer / espeak-ng (text to phonemes) | GPL-3.0; used only while generating, not part of the audio or the pack | |

According to its model card, Kokoro was trained only on permissively licensed or non-copyrighted audio
(public domain, Apache/MIT-licensed audio, and synthetic audio from commercial TTS services), with the
CC BY datasets it used credited there. Nothing from the speech tools is shipped: the plugin and the pack
contain only the finished Ogg files, and nothing is synthesised while the game runs.

## Replacing the voice

1. Record or generate each line in `resourcepack/simon-voice-lines.json` (the words are there).
   Mono, a clear and steady delivery, short silence at the start and end, about -15 LUFS.
2. Save each as `resourcepack/assets/arcade/sounds/simon_voice/<line>.ogg` (Ogg Vorbis, mono;
   `ffmpeg -i in.wav -ac 1 -c:a libvorbis -q:a 5 out.ogg`). Keep commands under about 2.5 s: the
   text types along with them and longer lines make every command slower.
3. `python resourcepack/build_pack.py` (it fails if a line is missing), upload the new zip and set the
   new sha1 in `server.properties` ([RESOURCE_PACK.md](RESOURCE_PACK.md)). Rebuild the plugin too, so
   it paces Simon with the new lengths (`sound-index.json` is bundled in the jar).
4. Listen with `/minigame qa simon voice all`.

Adding a command to the game adds a line to the library: `SimonVoiceLibraryTest` then fails until the
list is refreshed (`SIMON_VOICE_WRITE=1 ./gradlew test --tests *SimonVoiceLibraryTest`) and the clip
is generated.
