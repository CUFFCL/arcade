"""Generates Arcade's original placeholder audio into resourcepack/assets/arcade/sounds/.

    python resourcepack/tools/generate_audio.py            # everything
    python resourcepack/tools/generate_audio.py --sfx      # synthesised effects only
    python resourcepack/tools/generate_audio.py --voice    # Simon's voice lines only
    python resourcepack/tools/generate_audio.py --voice --missing   # only lines without a clip yet

Nothing here is copied from games, films or other media:
  * effects are synthesised from scratch with numpy (sine/saw/noise, envelopes, pitch sweeps);
  * Simon's lines are rendered offline with the Kokoro-82M speech model (Apache-2.0 weights) through
    kokoro-onnx (MIT), voice "am_michael", then processed with ffmpeg: a light room, presence boost,
    compression and loudness normalisation. See docs/SIMON_VOICE.md for the licences. The lines themselves come from resourcepack/simon-voice-lines.json, which
    the plugin's SimonVoiceLibrary writes; every line is one complete clip, nothing is sped up.
These are placeholders meant to be replaced by recorded or designed audio: drop a new .ogg with the
same name into the same folder and rebuild the pack (see docs/RESOURCE_PACK.md). Files that already
exist are only overwritten by this script, never by build_pack.py.

Requirements: Python 3 with numpy and ffmpeg (libvorbis) on PATH. --voice also needs `pip install kokoro-onnx`
and the model files kokoro-v1.0.onnx and voices-v1.0.bin (kokoro-onnx release "model-files-v1.0"); set
KOKORO_MODEL and KOKORO_VOICES to their paths. On Windows --voice also writes a
machine listening report: Windows speech recognition is given every line as a candidate and must pick the
right one for each clip.
"""
import math
import subprocess
import sys
import tempfile
import wave
from pathlib import Path

import numpy as np

ROOT = Path(__file__).resolve().parent.parent
SOUNDS = ROOT / "assets" / "arcade" / "sounds"
RATE = 48000

# Simon's lines: generated from the plugin (SimonVoiceLibrary), one clip each.
VOICE_LINES = ROOT / "simon-voice-lines.json"
VOICE_DIR = SOUNDS / "simon_voice"
# How the synthesiser should pronounce a few made-up words (the text players read stays as it is).
PRONOUNCE = {"Ximon": "Zymon", "Limon": "Lymon"}
# Commands are delivered at a steady pace; the big moments a little slower.
SLOW = {"let_the_games_begin", "intro", "nightmare", "final_round", "difficulty_increased", "you_win", "eliminated"}
# A host voice: a little warmth and presence, a light room, compression and even loudness.
HOST = ("highpass=f=70,equalizer=f=170:t=q:w=1.0:g=2,"
        "equalizer=f=2800:t=q:w=1.4:g=3,aecho=0.9:{room}:{echo}:{decay},"
        "acompressor=threshold=-20dB:ratio=2:attack=5:release=80,loudnorm=I=-15:TP=-1.5:LRA=6")
# keep the soft start and end of words (an "f" or "h" is quiet): trim only real silence, leave a margin
TRIM = ("silenceremove=start_periods=1:start_threshold=-60dB:start_silence=0.06,areverse,"
        "silenceremove=start_periods=1:start_threshold=-60dB:start_silence=0.08,areverse,")
MAX_VOICE_SECONDS = 8.0
# Kokoro voice used for every line (a US English male voice)
VOICE = "am_michael"
# Per-line tuning for very short lines the clarity check could not recognise with the defaults. The words
# stay exactly the same; only the pacing, a pause, the room, or (for "Sprint") the phonemes change.
# Keys: speed, room ("light" = less echo), text (what is spoken), phonemes (IPA, used instead of text).
TUNING = {
    "prefix_quick": {"speed": 1.05, "room": "light"},
    "cmd_jump": {"text": "Jump...", "speed": 0.85, "room": "light"},
    "cmd_move_forward": {"text": "Move, forward.", "speed": 0.85},
    "too_slow": {"speed": 0.85},
    "cmd_sprint": {"phonemes": "spɹɪnt.", "speed": 0.9, "room": "light"},
}


def voice_lines():
    import json
    return json.loads(VOICE_LINES.read_text(encoding="utf-8"))["lines"]


# ------------------------------------------------------------------ synthesis


def t(seconds):
    return np.arange(int(seconds * RATE)) / RATE


def env(n, attack=0.005, release=0.05, decay=None):
    e = np.ones(n)
    a = max(1, min(n, int(attack * RATE)))
    r = max(1, min(n, int(release * RATE)))
    e[:a] = np.linspace(0, 1, a)
    e[-r:] *= np.linspace(1, 0, r)
    if decay:
        e *= np.exp(-np.arange(n) / RATE / decay)
    return e


def osc(freq, seconds, kind="sine"):
    x = t(seconds)
    f = np.broadcast_to(np.asarray(freq, dtype=float), x.shape)
    phase = 2 * math.pi * np.cumsum(f) / RATE
    if kind == "sine":
        return np.sin(phase)
    if kind == "saw":
        return 2 * ((phase / (2 * math.pi)) % 1.0) - 1
    if kind == "square":
        return np.sign(np.sin(phase)) * 0.6
    if kind == "tri":
        return 2 * np.abs(2 * ((phase / (2 * math.pi)) % 1.0) - 1) - 1
    if kind == "bell":
        return np.sin(phase) + 0.35 * np.sin(2.01 * phase) + 0.15 * np.sin(3.98 * phase)
    raise ValueError(kind)


def tone(freq, seconds, kind="sine", decay=None, attack=0.005, release=0.05):
    return osc(freq, seconds, kind) * env(len(t(seconds)), attack, release, decay)


def sweep(f0, f1, seconds, kind="sine", decay=None, attack=0.005, release=0.05, curve=1.0):
    k = np.linspace(0, 1, len(t(seconds))) ** curve
    return tone(f0 + (f1 - f0) * k, seconds, kind, decay, attack, release)


def noise(seconds, decay=None, seed=7, attack=0.002, release=0.05):
    rng = np.random.default_rng(seed)
    n = len(t(seconds))
    return rng.uniform(-1, 1, n) * env(n, attack, release, decay)


def lowpass(x, cutoff):
    """One-pole low-pass; cutoff may be a number or a per-sample array (for filter sweeps)."""
    c = np.broadcast_to(np.asarray(cutoff, dtype=float), x.shape)
    a = np.exp(-2 * math.pi * c / RATE)
    y = np.empty_like(x)
    acc = 0.0
    for i in range(len(x)):
        acc = (1 - a[i]) * x[i] + a[i] * acc
        y[i] = acc
    return y


def highpass(x, cutoff):
    return x - lowpass(x, cutoff)


def seq(*parts):
    """(offset_seconds, signal) parts placed on one timeline."""
    length = max(int(o * RATE) + len(s) for o, s in parts)
    out = np.zeros(length)
    for o, s in parts:
        i = int(o * RATE)
        out[i:i + len(s)] += s
    return out


def tail(x, seconds=0.25, feedback=0.35, delay=0.07):
    """A short, dark echo tail so synthetic hits sit in a space instead of in a vacuum."""
    d = int(delay * RATE)
    out = np.concatenate([x, np.zeros(max(int(seconds * RATE), 4 * d))])
    for k in range(1, 5):
        g = feedback ** k
        out[d * k:d * k + len(x)] += x * g
    return lowpass(out, 5000)


def boom(seconds=1.0, f0=70, f1=28, seed=3, body=1.2, crack=0.7):
    thump = sweep(f0, f1, seconds, decay=seconds * 0.3) * body
    hiss = lowpass(noise(seconds, decay=seconds * 0.18, seed=seed), 1800) * crack
    return seq((0, thump), (0, hiss))


def normalize(x, peak=0.89):
    m = np.max(np.abs(x))
    return x * (peak / m) if m > 0 else x


NOTES = {"C4": 261.63, "E4": 329.63, "G4": 392.0, "A4": 440.0, "C5": 523.25, "D5": 587.33, "E5": 659.25,
         "G5": 783.99, "A5": 880.0, "C6": 1046.5, "E6": 1318.5, "G6": 1567.98, "B6": 1975.5}


def effects():
    """Every synthesised effect: path (folder/name) -> samples."""
    n = NOTES
    s = {}
    # ---------------------------------------------------------------- global
    s["global/invite"] = seq((0, tone(n["E6"], 0.35, "bell", decay=0.12)), (0.14, tone(n["B6"], 0.5, "bell", decay=0.18)))
    s["global/countdown"] = tone(880, 0.16, "bell", decay=0.05)
    chord = sum(tone(n[x], 0.75, "saw", decay=0.25) for x in ("C5", "E5", "G5", "C6"))
    s["global/go"] = seq((0, lowpass(chord, 3500) * 0.5), (0, lowpass(noise(0.4, decay=0.12), 2500) * 0.4),
                         (0.02, tone(n["C6"] * 2, 0.4, "bell", decay=0.12) * 0.3))
    rise = noise(0.9) * np.linspace(0, 1, len(t(0.9))) ** 2
    s["global/cinematic_start"] = seq((0, lowpass(rise, 1800) * 0.6), (0.9, boom(1.2, 55, 38)))
    pulses = [(i * 0.4, tone(660 if i % 2 == 0 else 880, 0.3, "square", decay=0.2) * 0.6) for i in range(4)]
    s["global/overtime"] = seq(*pulses, (0, sweep(110, 165, 1.6, "saw", decay=1.2) * 0.25))
    fan = [(o, tone(n[x], 0.5, "bell", decay=0.25) * 0.8) for o, x in ((0, "C5"), (0.15, "E5"), (0.3, "G5"), (0.45, "C6"))]
    fan.append((0.65, sum(tone(n[x], 1.8, "saw", decay=0.9, attack=0.03) for x in ("C5", "E5", "G5", "C6")) * 0.22))
    fan.append((0.65, tone(n["C6"] * 2, 1.4, "bell", decay=0.6) * 0.3))
    s["global/victory"] = seq(*fan)
    s["global/elimination"] = tail(seq((0, sweep(420, 90, 0.45, "tri", decay=0.3) * 0.7),
                                      (0, lowpass(noise(0.3, decay=0.08, seed=5), 1500) * 0.4)))
    s["global/loading_done"] = seq((0, tone(n["G5"], 0.18, "bell", decay=0.08)), (0.09, tone(n["C6"], 0.3, "bell", decay=0.12)))
    s["global/return_home"] = tail(seq((0, sweep(300, 900, 0.6, "sine", decay=0.5) * 0.4),
                                      (0.1, tone(n["E6"], 0.5, "bell", decay=0.25) * 0.4)), 0.4)
    s["global/final_phase"] = tail(seq((0, boom(0.9, 60, 30)), (0.05, sweep(220, 330, 1.0, "saw", decay=0.6) * 0.2)))
    # ---------------------------------------------------------------- hot potato: heat, fuse, pressure
    s["hot_potato/explode"] = tail(boom(1.0, 80, 30, seed=11, body=1.3), 0.3)
    s["hot_potato/receive"] = seq((0, lowpass(noise(0.35, decay=0.1, seed=21), 3000) * 0.5),
                                  (0, sweep(300, 700, 0.3, "saw", decay=0.15) * 0.35))
    s["hot_potato/fuse"] = highpass(noise(0.09, decay=0.03, seed=22), 2500) * 0.8
    s["hot_potato/pass"] = seq((0, sweep(900, 300, 0.18, "tri", decay=0.1) * 0.5),
                               (0, highpass(noise(0.18, decay=0.06, seed=23), 1200) * 0.4))
    s["hot_potato/final_warning"] = seq(*[(i * 0.11, tone(1400, 0.07, "square", decay=0.04) * 0.6) for i in range(6)])
    # ---------------------------------------------------------------- blastball: impact + energy whoosh
    punch = seq((0, lowpass(noise(0.12, decay=0.03, seed=31), 4000) * 0.9), (0, sweep(180, 60, 0.15, decay=0.06) * 1.0))
    whoosh = lowpass(noise(0.45, seed=32, attack=0.05, release=0.2), np.linspace(600, 5000, len(t(0.45)))) * 0.5
    s["blast_ball/deflect"] = tail(seq((0, punch), (0.02, whoosh), (0, tone(n["A5"], 0.25, "bell", decay=0.1) * 0.35)))
    s["blast_ball/incoming"] = seq((0, tone(n["E6"], 0.1, "square", decay=0.05) * 0.5),
                                   (0.12, tone(n["E6"], 0.1, "square", decay=0.05) * 0.5))
    s["blast_ball/speed_up"] = sweep(400, 1600, 0.35, "saw", decay=0.3) * 0.3
    s["blast_ball/boom"] = tail(boom(1.1, 75, 26, seed=33), 0.35)
    s["blast_ball/whoosh"] = whoosh
    # ---------------------------------------------------------------- pulse tiles: clean electronic
    s["pulse_tiles/reveal"] = seq((0, tone(n["C6"], 0.12, "square", decay=0.06) * 0.4),
                                  (0.08, tone(n["G6"], 0.2, "square", decay=0.1) * 0.4))
    s["pulse_tiles/safe"] = tone(n["E6"], 0.15, "sine", decay=0.07) * 0.5
    s["pulse_tiles/push"] = seq((0, highpass(noise(0.3, decay=0.09, seed=41), 800) * 0.6),
                                (0, sweep(250, 120, 0.25, decay=0.1) * 0.6))
    s["pulse_tiles/push_ready"] = seq((0, tone(n["A5"], 0.08, "square", decay=0.04) * 0.35),
                                      (0.07, tone(n["E6"], 0.12, "square", decay=0.06) * 0.35))
    s["pulse_tiles/drop"] = seq((0, sweep(500, 80, 0.6, "square", decay=0.35) * 0.35),
                                (0, lowpass(noise(0.5, decay=0.2, seed=42), 900) * 0.4))
    # ---------------------------------------------------------------- hexfall: failing floor
    s["hexfall/crack"] = highpass(noise(0.12, decay=0.025, seed=51), 1500) * 0.7
    s["hexfall/fade"] = seq((0, tone(1800, 0.12, "sine", decay=0.05) * 0.3), (0, highpass(noise(0.15, decay=0.04, seed=52), 3000) * 0.4))
    s["hexfall/fall"] = seq((0, lowpass(noise(0.5, decay=0.15, seed=53), 1200) * 0.6), (0, sweep(200, 60, 0.5, decay=0.2) * 0.5))
    s["hexfall/double_jump"] = seq((0, sweep(300, 1200, 0.25, "tri", decay=0.15) * 0.4),
                                   (0, highpass(noise(0.25, decay=0.08, seed=54), 2000) * 0.3))
    # ---------------------------------------------------------------- beacon blitz: power grid
    s["beacon_blitz/activate"] = tail(seq((0, sweep(110, 440, 0.8, "saw", attack=0.05, decay=0.6) * 0.35),
                                         (0.6, tone(n["E5"], 0.6, "bell", decay=0.3) * 0.4)), 0.4)
    s["beacon_blitz/capture"] = tone(n["C6"], 0.09, "sine", decay=0.04) * 0.45
    s["beacon_blitz/capture_complete"] = seq(*[(i * 0.08, tone(f, 0.3, "bell", decay=0.15) * 0.5)
                                              for i, f in enumerate((n["C5"], n["E5"], n["G5"], n["C6"]))])
    s["beacon_blitz/contested"] = (tone(220, 0.3, "saw", decay=0.2) + tone(233, 0.3, "saw", decay=0.2)) * 0.25
    # ---------------------------------------------------------------- core collapse: reactor, bass
    trem = 0.6 + 0.4 * np.sin(2 * math.pi * np.linspace(4, 14, len(t(1.4))) * t(1.4))
    s["core_collapse/charge"] = sweep(110, 440, 1.4, "saw", attack=0.05, release=0.08) * trem * 0.5
    s["core_collapse/wave"] = tail(seq((0, boom(0.9, 90, 32, seed=61, crack=0.4)),
                                      (0, sweep(1200, 200, 0.4, "tri", decay=0.2) * 0.25)), 0.4)
    s["core_collapse/wave_pass"] = lowpass(noise(0.4, seed=62, attack=0.08, release=0.25), 700) * 0.7
    s["core_collapse/escalation"] = seq(*[(i * 0.25, tone(55 * (i + 1), 0.3, "saw", decay=0.2) * 0.35) for i in range(4)])
    # ---------------------------------------------------------------- meteor panic
    s["meteor_panic/warning"] = seq(*[(i * 0.2, tone(700, 0.15, "square", decay=0.08) * 0.45) for i in range(3)])
    s["meteor_panic/whistle"] = sweep(2200, 500, 1.3, "sine", attack=0.2, release=0.1) * 0.35
    s["meteor_panic/impact"] = tail(boom(1.2, 65, 24, seed=71, body=1.4, crack=0.9), 0.4)
    s["meteor_panic/shockwave"] = lowpass(noise(0.7, seed=72, attack=0.01, release=0.4, decay=0.3), 600) * 0.8
    # ---------------------------------------------------------------- simon says: dark theatre
    drone = (tone(55, 6.0, "saw", attack=1.5, release=1.5) * 0.15 + tone(55.4, 6.0, "sine", attack=1.5, release=1.5) * 0.3
             + tone(82.4, 6.0, "sine", attack=2.0, release=1.5) * 0.12)
    s["simon_says/ambience"] = lowpass(drone, 400) + lowpass(noise(6.0, seed=81, attack=1.5, release=1.5), 250) * 0.15
    s["simon_says/activate"] = tail(seq((0, boom(0.8, 50, 30, seed=82, crack=0.3)), (0, tone(41, 1.2, "sine", decay=0.6) * 0.6)), 0.5)
    s["simon_says/difficulty_swell"] = sweep(40, 90, 1.6, "saw", attack=1.2, release=0.1) * 0.35 \
        + lowpass(noise(1.6, seed=83, attack=1.4, release=0.1), 500) * 0.3
    s["simon_says/difficulty_hit"] = tail(boom(1.0, 60, 28, seed=84, body=1.5, crack=0.5), 0.6)
    s["simon_says/heartbeat"] = seq((0, sweep(70, 40, 0.18, decay=0.08) * 1.0), (0.22, sweep(60, 35, 0.18, decay=0.08) * 0.7))
    s["simon_says/correct"] = seq((0, tone(784, 0.12, "bell", decay=0.06)), (0.08, tone(1175, 0.18, "bell", decay=0.08)))
    s["simon_says/wrong_buzz"] = (tone(110, 0.4, "saw", decay=0.25) + tone(116.5, 0.4, "saw", decay=0.25)) * 0.35
    # ---------------------------------------------------------------- void gaze: supernatural
    s["void_gaze/eye_open"] = tail(seq((0, sweep(60, 30, 1.2, "saw", attack=0.3, decay=0.8) * 0.4),
                                      (0, lowpass(noise(1.2, seed=91, attack=0.4, decay=0.6), 400) * 0.5)), 0.6)
    s["void_gaze/eye_close"] = sweep(200, 60, 0.6, "sine", decay=0.3) * 0.5
    s["void_gaze/exposed"] = seq((0, tone(1500, 0.5, "sine", decay=0.3) * 0.3), (0, tone(1580, 0.5, "sine", decay=0.3) * 0.3))
    s["void_gaze/cover_warn"] = seq(*[(i * 0.09, highpass(noise(0.05, decay=0.015, seed=92 + i), 2500) * 0.6) for i in range(5)])
    s["void_gaze/cover_vanish"] = tail(seq((0, sweep(900, 120, 0.5, "tri", decay=0.3) * 0.4),
                                          (0, highpass(noise(0.4, decay=0.12, seed=97), 1500) * 0.4)), 0.4)
    s["void_gaze/cover_restore"] = sweep(120, 700, 0.5, "tri", decay=0.35) * 0.35
    # ---------------------------------------------------------------- rift run: warp
    s["rift_run/spawn"] = tail(seq((0, sweep(80, 400, 0.6, "saw", attack=0.2, decay=0.5) * 0.3),
                                  (0, lowpass(noise(0.6, seed=111, attack=0.3), 1200) * 0.3)), 0.4)
    s["rift_run/pulse"] = tone(196, 0.5, "sine", attack=0.1, decay=0.3) * 0.5 * (0.6 + 0.4 * np.sin(2 * math.pi * 9 * t(0.5)))
    s["rift_run/enter"] = tail(sweep(300, 1500, 0.35, "tri", decay=0.25) * 0.45, 0.3)
    s["rift_run/wrong"] = tail(seq((0, sweep(400, 50, 0.7, "saw", decay=0.4) * 0.4),
                                  (0, lowpass(noise(0.6, seed=112, decay=0.3), 800) * 0.5)), 0.5)
    # ---------------------------------------------------------------- time bomb: clockwork
    s["time_bomb/tick"] = highpass(noise(0.03, decay=0.008, seed=121), 3000) * 0.8 + tone(2400, 0.03, decay=0.01) * 0.2
    s["time_bomb/low_warning"] = seq((0, tone(988, 0.1, "square", decay=0.05) * 0.4), (0.15, tone(988, 0.1, "square", decay=0.05) * 0.4))
    s["time_bomb/pickup"] = seq(*[(i * 0.05, tone(f, 0.2, "bell", decay=0.1) * 0.4)
                                 for i, f in enumerate((n["C6"], n["E6"], n["G6"]))])
    s["time_bomb/restored"] = sweep(500, 1500, 0.4, "sine", decay=0.25) * 0.35
    s["time_bomb/danger"] = seq(*[(i * 0.12, tone(1200, 0.06, "square", decay=0.03) * 0.5) for i in range(8)])
    s["time_bomb/overtime"] = seq((0, boom(0.8, 70, 30, seed=122)), (0.1, seq(*[(i * 0.1, tone(2000, 0.04, decay=0.02) * 0.4)
                                                                               for i in range(10)])))
    return {k: normalize(v) for k, v in s.items()}


# ------------------------------------------------------------------ output


def write_wav(path, samples, rate=RATE):
    pcm = (np.clip(samples, -1, 1) * 32767).astype("<i2")
    with wave.open(str(path), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(rate)
        w.writeframes(pcm.tobytes())


def to_ogg(src, dst, filters=None):
    dst.parent.mkdir(parents=True, exist_ok=True)
    cmd = ["ffmpeg", "-y", "-loglevel", "error", "-i", str(src)]
    if filters:
        cmd += ["-af", filters]
    cmd += ["-ac", "1", "-ar", str(RATE), "-c:a", "libvorbis", "-q:a", "5", "-map_metadata", "-1",
            "-fflags", "+bitexact", "-flags:a", "+bitexact", str(dst)]
    subprocess.run(cmd, check=True)


def duration(path):
    out = subprocess.run(["ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0", str(path)],
                         check=True, capture_output=True, text=True).stdout.strip()
    return float(out)


def render_voice(tmp, only_missing=False):
    all_lines = voice_lines()
    lines = all_lines
    if only_missing:
        # only lines that have no clip yet: the existing clips stay byte for byte as they are
        lines = {t: x for t, x in all_lines.items() if not (VOICE_DIR / f"{t}.ogg").exists()}
        if not lines:
            print("voice  nothing missing")
            return
    spoken = {}
    for token, text in lines.items():
        for word, sound in PRONOUNCE.items():
            text = text.replace(word, sound)
        spoken[token] = text
    import os
    from kokoro_onnx import Kokoro
    model, voices = os.environ.get("KOKORO_MODEL"), os.environ.get("KOKORO_VOICES")
    if not model or not voices:
        raise SystemExit("set KOKORO_MODEL and KOKORO_VOICES (see docs/SIMON_VOICE.md)")
    tts = Kokoro(model, voices)
    for token, text in spoken.items():
        # the big moments a little slower; nothing is ever sped up
        tune = TUNING.get(token, {})
        speed = tune.get("speed", 0.9 if token in SLOW else 1.0)
        if "phonemes" in tune:
            samples, rate = tts.create(tune["phonemes"], voice=VOICE, speed=speed, lang="en-us", is_phonemes=True)
        else:
            samples, rate = tts.create(tune.get("text", text), voice=VOICE, speed=speed, lang="en-us")
        write_wav(tmp / f"{token}.wav", np.asarray(samples, dtype=float), rate)
    VOICE_DIR.mkdir(parents=True, exist_ok=True)
    for old in VOICE_DIR.glob("*.ogg"):
        if old.stem not in all_lines:
            old.unlink()
    rendered = []
    for token in lines:
        big = token in SLOW
        light = TUNING.get(token, {}).get("room") == "light"
        chain = HOST.format(room="0.2" if light else "0.4", echo="45|90" if big else ("20" if light else "28"),
                            decay="0.14|0.07" if big else ("0.05" if light else "0.10"))
        mid = tmp / f"{token}.host.wav"
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", str(tmp / f"{token}.wav"), "-af", TRIM + chain,
                        "-ar", str(RATE), "-ac", "1", str(mid)], check=True)
        length = duration(mid)
        if length > MAX_VOICE_SECONDS:
            raise SystemExit(f"voice line '{token}' is {length:.2f}s, longer than {MAX_VOICE_SECONDS}s")
        to_ogg(mid, VOICE_DIR / f"{token}.ogg")
        rendered.append((token, mid, length))
        print(f"voice  simon_voice/{token}  {length:.2f}s  {lines[token]}")
    listen(tmp, lines, rendered, report_name="simon-voice-report-new.txt" if only_missing else "simon-voice-report.txt",
           candidates_from=all_lines)


def listen(tmp, lines, rendered, report_name="simon-voice-report.txt", candidates_from=None):
    """Machine listening: Windows speech recognition picks, for each clip, the most likely line."""
    import json
    report = ROOT / report_name
    inputs = []
    for token, wav, _ in rendered:
        rec = tmp / f"{token}.16k.wav"
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", str(wav), "-af", "adelay=300,apad=pad_dur=0.4",
                        "-ar", "16000", str(rec)], check=True)
        inputs.append(str(rec))
    candidates = sorted({t.rstrip(".") for t in (candidates_from or lines).values()})
    (tmp / "candidates.json").write_text(json.dumps(candidates), encoding="utf-8")
    (tmp / "inputs.json").write_text(json.dumps(inputs), encoding="utf-8")
    ps = tmp / "listen.ps1"
    ps.write_text(r"""
Add-Type -AssemblyName System.Speech
$choices = Get-Content -Raw -Encoding UTF8 (Join-Path $PSScriptRoot 'candidates.json') | ConvertFrom-Json
$files = Get-Content -Raw -Encoding UTF8 (Join-Path $PSScriptRoot 'inputs.json') | ConvertFrom-Json
$c = New-Object System.Speech.Recognition.Choices
foreach ($x in $choices) { $c.Add($x) }
$grammar = New-Object System.Speech.Recognition.Grammar((New-Object System.Speech.Recognition.GrammarBuilder($c)))
foreach ($f in $files) {
  $r = New-Object System.Speech.Recognition.SpeechRecognitionEngine([System.Globalization.CultureInfo]'en-US')
  $r.LoadGrammar($grammar)
  $r.SetInputToWaveFile($f)
  $res = $r.Recognize()
  if ($res) { "{0}`t{1:N2}" -f $res.Text, $res.Confidence } else { "-`t0" }
  $r.Dispose()
}
""", encoding="utf-8")
    out = subprocess.run(["powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", str(ps)], check=True,
                         capture_output=True, text=True).stdout.strip().splitlines()
    ok = 0
    rows = []
    for (token, _, length), line in zip(rendered, out):
        heard, conf = (line.split("\t") + ["0"])[:2]
        good = heard == lines[token].rstrip(".")
        ok += good
        rows.append(f"{'OK  ' if good else 'MISS'} {length:5.2f}s  {token:32} {lines[token]!r:40} heard {heard!r} ({conf})")
    summary = (f"{ok}/{len(rendered)} clips recognised as their own line by Windows speech recognition "
               f"(a machine check for clarity, not a human listening test)")
    report.write_text(summary + "\n\n" + "\n".join(rows) + "\n", encoding="utf-8")
    print(summary)


def main():
    sfx = "--voice" not in sys.argv
    voice = "--sfx" not in sys.argv
    with tempfile.TemporaryDirectory() as d:
        tmp = Path(d)
        if sfx:
            for name, samples in effects().items():
                wav = tmp / (name.replace("/", "_") + ".wav")
                write_wav(wav, samples)
                to_ogg(wav, SOUNDS / f"{name}.ogg")
                print(f"sfx    {name}  {len(samples) / RATE:.2f}s")
        if voice:
            render_voice(tmp, only_missing="--missing" in sys.argv)


if __name__ == "__main__":
    main()
