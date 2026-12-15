"""Prepare and verify the portable mod, then make an importable Modrinth pack."""
import argparse
from collections import Counter
import hashlib
import json
from pathlib import Path
import re
import shutil
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parents[2]
BUILD = ROOT / "build"
TOOLS = ROOT / "tools/release"
ASSETS = "assets/comprehensible-input/"
RESOURCES = BUILD / "portable-resources"
SPEECH = BUILD / "portable-speech"
VOICE = "Mandarin (Offline)"
VERSION = "1.0.0-beta.1"
BASE = "comprehensible-input-" + VERSION
CLIP = re.compile(r"pack_[0-9a-f]{32}")
INDEX = {15: "offline-15.json", 50: "offline-50.json", 150: "offline.json"}
FABRIC_API = {
    "path": "mods/fabric-api-0.169.3+26.4.jar",
    "hashes": {
        "sha1": "ede5bb9554c0e693211e94fd600bc047c40cc0f4",
        "sha512": "4c9ff353ab454881448714bbbeceff68578822fb18455b6f2cd980ab43b3398b00a4bae06957c7f9bdc9ae3b800f27968530100f810eb194cb45cb32245b2f55",
    },
    "env": {"client": "required", "server": "unsupported"},
    "downloads": ["https://cdn.modrinth.com/data/P7dR8mSH/versions/QTMtwM7B/fabric-api-0.169.3%2B26.4.jar"],
    "fileSize": 1838436,
}


def require(condition, reason):
    if not condition:
        raise ValueError(reason)


def write_json(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, ensure_ascii=False, sort_keys=True, separators=(",", ":")), encoding="utf-8")


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def dictionary():
    # Keep only fields consumed by LearnerNarration. Exclude study notes, HSK
    # source IDs, review forms, levels and non-runtime material.
    data = json.loads((ROOT / "docs/learning/object-levels.json").read_text(encoding="utf-8"))
    def select(group, fields):
        return {key: {k: v for k, v in item.items() if k in fields}
                for key, item in data[group].items()}
    return {"entries": select("entries", {"original", "beginner", "intermediate", "rule", "use"}),
            "terms": select("terms", {"pinyin", "english"})}


def basics(folder):
    write_json(folder / ASSETS / "language/object-levels.json", dictionary())
    shutil.copyfile(TOOLS / "NOTICE.txt", folder / "NOTICE.txt")


def event(key):
    return {"sounds": [{"name": "comprehensible-input:" + key}]}


def prepare(folder):
    import soundfile as sf
    import numpy as np
    script = json.loads((BUILD / "release-readings.json").read_text(encoding="utf-8"))
    rows = json.loads((SPEECH / "index.json").read_text(encoding="utf-8"))
    wanted = {(r["text"], r["rate"]): r["pinyin"] for r in script}
    require(len(wanted) == len(rows) == len(script), "Reading count changed")
    sounds = {"system_voice": {"sounds": [{"name": "fabric-sound-api-v1:empty", "stream": True}]}}
    indices = {r: {} for r in INDEX}
    target = folder / ASSETS / "sounds"
    target.mkdir(parents=True)
    for row in rows:
        text, rate, key = row["text"], row["rate"], row["id"]
        require(wanted.pop((text, rate)) == row["pinyin"], "Changed reading: " + text)
        require(CLIP.fullmatch(key) and key not in sounds, "Unexpected or duplicate sound ID")
        clip = SPEECH / (key + ".ogg")
        require(not clip.is_symlink() and clip.is_file(), f"Missing generated clip: {text} ({rate})")
        audio, hz = sf.read(clip, dtype="float32")
        require(hz == 24000 and audio.ndim == 1 and 0.18 < len(audio) / hz < 10
                and np.isfinite(audio).all() and 0.03 < np.max(np.abs(audio)) < 1.01,
                f"Invalid audio: {text} ({rate})")
        shutil.copyfile(clip, target / clip.name)
        indices[rate][text] = key
        sounds[key] = event(key)
    for rate, filename in INDEX.items():
        write_json(folder / ASSETS / filename, {VOICE: indices[rate]})
    write_json(folder / ASSETS / "sounds.json", sounds)
    print("Validated offline readings", Counter(row["rate"] for row in rows))


def restore(folder, jar):
    # Rebuild from a verified published JAR on any development machine.
    require(digest(jar) == (TOOLS / "release.sha256").read_text().split()[0], "Wrong public JAR")
    with zipfile.ZipFile(jar) as source:
        for name in source.namelist():
            path = name.removeprefix(ASSETS)
            if path in [*INDEX.values(), "sounds.json"] or re.fullmatch(r"sounds/pack_[0-9a-f]{32}\.ogg", path):
                dest = folder / ASSETS / path
                dest.parent.mkdir(parents=True, exist_ok=True)
                dest.write_bytes(source.read(name))


def verify(jar):
    with zipfile.ZipFile(jar) as src:
        files = [p for p in src.namelist() if not p.endswith("/")]
        require(len(files) == len(set(files)) and src.testzip() is None, "Duplicate or damaged files")
        mod = json.loads(src.read("fabric.mod.json"))
        require(mod["id"] == "comprehensible-input" and mod["version"] == VERSION
                and mod["environment"] == "client" and mod["depends"]["minecraft"] == "~26.4", "Wrong mod metadata")
        require(src.read("NOTICE.txt") == (TOOLS / "NOTICE.txt").read_bytes(), "Missing credits")
        require(json.loads(src.read(ASSETS + "language/object-levels.json")) == dictionary(), "Unfiltered dictionary")
        events = json.loads(src.read(ASSETS + "sounds.json"))
        ids = set()
        for rate, path in INDEX.items():
            index = json.loads(src.read(ASSETS + path))
            require(set(index) == {VOICE} and index[VOICE], f"Wrong narrator for {rate}")
            for text, key in index[VOICE].items():
                require(CLIP.fullmatch(key) and key not in ids and events.get(key) == event(key), "Wrong asset: " + text)
                ids.add(key)
        require(set(events) == ids | {"system_voice"}, "Unexpected voice events")
        audio = {ASSETS + "sounds/" + key + ".ogg" for key in ids}
        require({f for f in files if f.endswith(".ogg")} == audio, "Extra or missing recordings")
        private = ROOT / "src/main/resources" / ASSETS / "sounds"
        excluded = {digest(p) for p in private.glob("*.ogg") if not p.name.startswith("pack_")}
        for name in files:
            data = src.read(name)
            if name in audio:
                require(data.startswith(b"OggS") and hashlib.sha256(data).hexdigest() not in excluded, "Unapproved audio")
                require(data == (RESOURCES / name).read_bytes(), "Audio differs from release staging")
                continue
            allowed = (name in {"fabric.mod.json", "comprehensible-input.client.mixins.json", "NOTICE.txt",
                                "META-INF/MANIFEST.MF", "LICENSE_comprehensible-input"}
                       or re.fullmatch(r"com/plortinus/comprehensibleinput/(?:[a-z]+/)*[\w$]+\.class", name)
                       or name in {ASSETS + f for f in [*INDEX.values(), "sounds.json", "sentences.json", "icon.png"]}
                       or re.fullmatch(ASSETS + r"(lang|language)/[\w-]+\.json", name))
            require(allowed and b"/Users/" not in data and b"Downloads/HSK" not in data, "Unexpected content: " + name)
        print(f"Verified {len(ids)} recordings and {len(files)} public files in {jar.name}")


def bundle():
    jar = BUILD / "libs" / (BASE + ".jar")
    verify(jar)
    out = ROOT / "out/releases" / VERSION
    out.mkdir(parents=True, exist_ok=True)
    manifest = {"formatVersion": 1, "game": "minecraft", "versionId": VERSION,
                "name": "Comprehensible Input · Mandarin",
                "summary": "Play with spoken Mandarin, pinyin and English captions.",
                "files": [FABRIC_API], "dependencies": {"minecraft": "26.4", "fabric-loader": "0.20.1"}}
    dest = out / jar.name
    shutil.copyfile(jar, dest)
    pack = out / (BASE + ".mrpack")
    embedded = "overrides/mods/" + jar.name
    with zipfile.ZipFile(pack, "w", zipfile.ZIP_DEFLATED) as archive:
        archive.writestr("modrinth.index.json", json.dumps(manifest, ensure_ascii=False))
        archive.write(dest, embedded)
    with zipfile.ZipFile(pack) as archive:
        require(archive.namelist() == ["modrinth.index.json", embedded]
                and json.loads(archive.read("modrinth.index.json")) == manifest
                and archive.read(embedded) == dest.read_bytes(), "Invalid Modrinth pack")
    sums = "".join(f"{digest(p)}  {p.name}\n" for p in (dest, pack))
    (out / "SHA256SUMS.txt").write_text(sums, encoding="utf-8")
    print(sums, end="")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("action", choices=["dictionary", "prepare", "restore", "bundle"])
    parser.add_argument("--jar", type=Path)
    args = parser.parse_args()
    if args.action == "bundle":
        bundle()
    elif args.action == "dictionary":
        basics(RESOURCES)
    else:
        if args.action == "restore" and not args.jar:
            parser.error("restore requires --jar")
        BUILD.mkdir(exist_ok=True)
        with tempfile.TemporaryDirectory(dir=BUILD) as directory:
            stage = Path(directory) / "assets-ready"
            basics(stage)
            if args.action == "prepare":
                prepare(stage)
            else:
                restore(stage, args.jar)
            if RESOURCES.exists():
                RESOURCES.rename(Path(directory) / "previous")
            stage.rename(RESOURCES)
