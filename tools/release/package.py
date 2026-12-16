"""Restore the published Serena resources for a local source build."""
import argparse
import hashlib
from pathlib import Path
import re
import shutil
import tempfile
import zipfile


HERE = Path(__file__).resolve().parent
PROJECT = HERE.parents[1]
ASSETS = "assets/comprehensible-input/"
INDEXES = {"sounds.json", "offline.json", "offline-15.json", "offline-50.json"}
CLIP = re.compile(r"sounds/pack_[0-9a-f]{32}\.ogg")


def restore(jar: Path) -> None:
    expected, _ = (HERE / "release.sha256").read_text(encoding="utf-8").split()
    output = PROJECT / "build" / "serena"
    target = output / "resources"
    with jar.open("rb") as source:
        digest = hashlib.sha256()
        for block in iter(lambda: source.read(1024 * 1024), b""):
            digest.update(block)
        if digest.hexdigest() != expected:
            raise SystemExit("SHA-256 mismatch. Choose the official Serena.7 mod JAR from this release.")
        source.seek(0)
        output.mkdir(parents=True, exist_ok=True)
        if target.is_symlink() or (target.exists() and not target.is_dir()):
            raise SystemExit("Check the existing build/serena/resources path.")
        with tempfile.TemporaryDirectory(dir=output) as temp, zipfile.ZipFile(source) as archive:
            staging = Path(temp) / "resources"
            assets = staging / ASSETS
            (assets / "sounds").mkdir(parents=True)
            (assets / "language").mkdir()
            restored = set()
            for item in archive.infolist():
                if not item.filename.startswith(ASSETS):
                    continue
                name = item.filename[len(ASSETS):]
                if name in INDEXES or CLIP.fullmatch(name):
                    with archive.open(item) as src, (assets / name).open("xb") as dst:
                        shutil.copyfileobj(src, dst)
                    restored.add(name)
            if not INDEXES.issubset(restored) or len(restored - INDEXES) != 6794:
                raise SystemExit("Incomplete Mandarin audio resources.")
            shutil.copyfile(PROJECT / "docs/learning/object-levels.json", assets / "language/object-levels.json")
            shutil.copyfile(HERE / "NOTICE-serena.txt", staging / "NOTICE.txt")
            previous = Path(temp) / "previous"
            if target.is_dir():
                target.rename(previous)
            try:
                staging.rename(target)
            except OSError:
                if previous.is_dir():
                    previous.rename(target)
                raise
    print("Verified the mod JAR and restored 6,794 Serena recordings. Run the Gradle build next.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("command", choices=["restore"])
    parser.add_argument("--jar", required=True, type=Path, help="Official Mandarin Immersion Serena.7 mod JAR")
    restore(parser.parse_args().jar)
