"""Self-test for build_pack.py:  python resourcepack/tools/test_build_pack.py

Builds a throw-away pack in a temporary folder and checks that the builder finds missing, unused,
badly named and broken files, groups variants, writes aliases and refuses to build a broken pack.
"""
import json
import shutil
import sys
import tempfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
import build_pack  # noqa: E402


def main():
    real = build_pack.SOUNDS
    sample = next(real.rglob("*.ogg"))
    with tempfile.TemporaryDirectory() as d:
        root = Path(d)
        assets = root / "assets" / "arcade"
        sounds = assets / "sounds"
        (sounds / "blast_ball").mkdir(parents=True)
        (sounds / "simon_says").mkdir(parents=True)
        shutil.copy(sample, sounds / "blast_ball" / "deflect.ogg")
        shutil.copy(sample, sounds / "blast_ball" / "deflect__2.ogg")
        shutil.copy(sample, sounds / "simon_says" / "jump.ogg")
        shutil.copy(sample, sounds / "simon_says" / "unused_line.ogg")
        (sounds / "simon_says" / "Bad Name.ogg").write_bytes(sample.read_bytes())
        (sounds / "simon_says" / "broken.ogg").write_bytes(b"not audio at all, just text" * 4)
        (sounds / "simon_says" / "notes.txt").write_text("hello")
        build_pack.ROOT, build_pack.ASSETS, build_pack.SOUNDS = root, assets, sounds

        events, problems, notes = build_pack.scan()
        assert len(events["blast_ball.deflect"]) == 2, "variants grouped into one event"
        assert any("Bad Name" in p for p in problems), "bad names are invalid"
        assert any("broken.ogg" in p for p in problems), "broken audio is invalid"
        assert any("notes.txt" in p for p in problems), "non-ogg files are reported"
        assert build_pack.resolve("simon.jump", events) == "simon_says.jump", "old names resolve"
        assert build_pack.resolve("blast_ball.missing", events) is None

        build_pack.referenced = lambda configs: {"blast_ball.deflect", "simon_says.jump", "global.countdown"}
        assert build_pack.main(["--check"]) == 1, "missing global.countdown and invalid files fail the build"

        for bad in ("Bad Name.ogg", "broken.ogg", "notes.txt"):
            (sounds / "simon_says" / bad).unlink()
        build_pack.referenced = lambda configs: {"blast_ball.deflect", "simon_says.jump"}
        build_pack.OUT = root / "out"
        assert build_pack.main([]) == 0, "a clean pack builds"
        written = json.loads((assets / "sounds.json").read_text(encoding="utf-8"))
        assert len(written["blast_ball.deflect"]["sounds"]) == 2
        assert written["simon.jump"]["sounds"][0]["type"] == "event", "alias for the old event name"
        index = json.loads((root / "sound-index.json").read_text(encoding="utf-8"))["events"]
        assert index["simon_says.unused_line"]["ticks"] > 0
        assert (root / "out" / "Arcade-ResourcePack.zip").is_file()
    print("build_pack self-test passed")


if __name__ == "__main__":
    main()
