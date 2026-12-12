"""Regenerates src/main/resources/defaults-history.yml from the git history of the bundled files.

Run from the repository root before a release whenever a default text or value changed:

    python tools/defaults-history/generate.py

Needs git, Java 21 and the snakeyaml jar from the Gradle cache (found automatically).
"""
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

FILES = ["messages.yml", "games.yml", "config.yml", "rewards.yml", "sounds.yml"]
ROOT = Path(__file__).resolve().parents[2]


def snakeyaml():
    cache = Path.home() / ".gradle" / "caches" / "modules-2" / "files-2.1" / "org.yaml" / "snakeyaml"
    jars = sorted(j for j in cache.rglob("snakeyaml-*.jar") if "sources" not in j.name)
    if not jars:
        sys.exit("snakeyaml jar not found in the Gradle cache; run ./gradlew build once")
    return jars[-1]


def main():
    work = Path(tempfile.mkdtemp())
    try:
        args = []
        for name in FILES:
            resource = f"src/main/resources/{name}"
            paths = [str(ROOT / resource)]
            commits = subprocess.run(["git", "log", "--format=%h", "--", resource], cwd=ROOT,
                                     capture_output=True, text=True, check=True).stdout.split()
            for commit in commits:
                for ref in (commit + "^", commit):
                    shown = subprocess.run(["git", "show", f"{ref}:{resource}"], cwd=ROOT, capture_output=True)
                    if shown.returncode == 0 and shown.stdout:
                        path = work / f"{ref.replace('^', '_parent')}-{name}"
                        path.write_bytes(shown.stdout)
                        paths.append(str(path))
            args.append(name + "=" + ";".join(paths))
        out = ROOT / "src" / "main" / "resources" / "defaults-history.yml"
        subprocess.run(["java", "-cp", str(snakeyaml()), str(Path(__file__).with_name("GenHistory.java")), str(out)] + args,
                       check=True)
        print("written", out)
    finally:
        shutil.rmtree(work, ignore_errors=True)


if __name__ == "__main__":
    main()
