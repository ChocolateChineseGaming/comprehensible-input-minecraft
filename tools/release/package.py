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
VERSIONS = dict(line.split("=", 1) for line in (ROOT / "gradle.properties").read_text().splitlines()
                if line.startswith(("version=", "serena_version=", "beta_version=")))
VERSION = VERSIONS["beta_version"]
SERENA_VERSION = VERSIONS["serena_version"]
SERENA_BASENAME = "mandarin-immersion-" + SERENA_VERSION
SERENA_RESOURCES = BUILD / "serena/resources"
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
    with path.open("rb") as stream:
        return checksum(stream)


def checksum(stream):
    digest = hashlib.sha256()
    for block in iter(lambda: stream.read(1024 * 1024), b""):
        digest.update(block)
    return digest.hexdigest()


def dictionary():
    # Keep the spoken names and their History labels. Exclude study notes,
    # HSK source IDs and review forms.
    data = json.loads((ROOT / "docs/learning/object-levels.json").read_text(encoding="utf-8"))
    def select(group, fields):
        return {key: {k: v for k, v in item.items() if k in fields}
                for key, item in data[group].items()}
    return {"entries": select("entries", {"original", "beginner", "intermediate", "rule", "use"}),
            "terms": select("terms", {"pinyin", "english", "track", "level"})}


def credits(serena):
    return TOOLS / ("NOTICE-serena.txt" if serena else "NOTICE.txt")


def basics(folder, serena=False):
    write_json(folder / ASSETS / "language/object-levels.json", dictionary())
    shutil.copyfile(credits(serena), folder / "NOTICE.txt")


def event(key):
    return {"sounds": [{"name": "comprehensible-input:" + key}]}


def previous_ids(jar):
    # Saved history and pending Anki cards reference sound IDs. Read the mapping only,
    # never the old audio. Newly covered readings receive new IDs.
    require(digest(jar) == (TOOLS / "beta.sha256").read_text().split()[0], "Wrong reference JAR")
    with zipfile.ZipFile(jar) as source:
        return {(text, rate): asset for rate, path in INDEX.items()
                for text, asset in json.loads(source.read(ASSETS + path))[VOICE].items()}


def retained_ids(previous):
    # The SHA-pinned beta stored only text and rate. Its dictionary templates
    # have these exact prefixes. Current game content is selected by action.
    from serena import release_sentence
    queries = ("我拿着", "我手里拿着", "我有", "我身上有", "我的准星对着", "我的准星指着")
    return {pair: sound for pair, sound in previous.items()
            if release_sentence(pair[0]) and not (pair[1] == 150 and pair[0].startswith(queries))}


def prepare(folder, reference=None):
    import soundfile as sf
    import numpy as np
    if reference is not None:
        from serena import encode, plan, selected
        script = plan()
        previous = retained_ids(previous_ids(reference))
        rows = selected(script, previous)
    else:
        script = json.loads((BUILD / "release-readings.json").read_text(encoding="utf-8"))
        rows = json.loads((SPEECH / "index.json").read_text(encoding="utf-8"))
    wanted = {(r["text"], r["rate"]): r["pinyin"] for r in script}
    require(len(wanted) == len(rows) == len(script), "Reading count changed")
    if reference is not None:
        require(previous.keys() <= wanted.keys(), "Missing previous replay readings")
    sounds = {"system_voice": {"sounds": [{"name": "fabric-sound-api-v1:empty", "stream": True}]}}
    indices = {r: {} for r in INDEX}
    target = folder / ASSETS / "sounds"
    target.mkdir(parents=True)
    for row in rows:
        text, rate, key = row["text"], row["rate"], row["id"]
        require(wanted.pop((text, rate)) == row["pinyin"], "Changed reading: " + text)
        require(CLIP.fullmatch(key) and key not in sounds, "Unexpected or duplicate sound ID")
        clip = target / (key + ".ogg")
        if reference is not None:
            encode(row, clip)
        else:
            source = SPEECH / clip.name
            require(not source.is_symlink() and source.is_file(), f"Missing generated clip: {text} ({rate})")
            shutil.copyfile(source, clip)
        audio, hz = sf.read(clip, dtype="float32")
        require(hz == 24000 and audio.ndim == 1 and 0.18 < len(audio) / hz < 10
                and np.isfinite(audio).all() and 0.03 < np.max(np.abs(audio)) < 1.01,
                f"Invalid audio: {text} ({rate})")
        indices[rate][text] = key
        sounds[key] = event(key)
    for rate, filename in INDEX.items():
        write_json(folder / ASSETS / filename, {VOICE: indices[rate]})
    write_json(folder / ASSETS / "sounds.json", sounds)
    print("Validated offline readings", Counter(row["rate"] for row in rows))


def restore(folder, jar, serena=False):
    # Only recordings, indexes and the sound map may cross the release boundary.
    # Dictionary data, notices and executable code always come from this checkout.
    pin = TOOLS / ("release.sha256" if serena else "beta.sha256")
    expected, filename = pin.read_text().split()
    with jar.open("rb") as stream:
        require(checksum(stream) == expected, f"SHA-256 mismatch. Expected {filename} from {pin.name}")
        stream.seek(0)
        with zipfile.ZipFile(stream) as source:
            version = json.loads(source.read("fabric.mod.json"))["version"]
            require(filename.endswith(f"-{version}.jar"), "Wrong audio source version")
            indexes = {*INDEX.values(), "sounds.json"}
            restored = set()
            for item in source.infolist():
                if not item.filename.startswith(ASSETS):
                    continue
                path = item.filename.removeprefix(ASSETS)
                if path in indexes or re.fullmatch(r"sounds/pack_[0-9a-f]{32}\.ogg", path):
                    dest = folder / ASSETS / path
                    dest.parent.mkdir(parents=True, exist_ok=True)
                    with source.open(item) as src, dest.open("xb") as dst:
                        shutil.copyfileobj(src, dst)
                    restored.add(path)
            require(indexes <= restored and len(restored - indexes) > 0, "Incomplete voice resources")
            if serena:
                require(len(restored - indexes) == 8778, "Unexpected Serena recording count")
        print(f"Restored {len(restored - indexes)} verified recordings from {filename}")


def verify_client_entries(src):
    # JAR manifests fold long values onto continuation lines starting with one space.
    manifest = src.read("META-INF/MANIFEST.MF").decode("utf-8").replace("\r\n", "\n").replace("\n ", "")
    headers = dict(line.split(": ", 1) for line in manifest.splitlines() if ": " in line)
    declared = set(headers.get("Fabric-Loom-Client-Only-Entries", "").split(";"))
    files = set(src.namelist())
    classes = {name for name in files if name.startswith("com/plortinus/comprehensibleinput/client/")
               and name.endswith(".class")}
    require(classes and classes == {name for name in declared if name.endswith(".class")}
            and "comprehensible-input.client.mixins.json" in declared & files,
            "Incomplete Fabric client manifest. Rebuild with --no-configuration-cache --rerun-tasks.")


def verify_default():
    base = BUILD / "libs" / ("comprehensible-input-" + VERSIONS["version"])
    for suffix in (".jar", "-sources.jar"):
        with zipfile.ZipFile(str(base) + suffix) as src:
            files = src.namelist()
            require(not any(f.lower().endswith((".ogg", ".wav")) or f.startswith(ASSETS + "offline")
                            for f in files), "Unexpected recordings or voice indexes in " + src.filename)
            if suffix == ".jar":
                require(json.loads(src.read("fabric.mod.json"))["version"] == VERSIONS["version"],
                        "Unexpected default mod version")
                require(set(json.loads(src.read(ASSETS + "sounds.json"))) == {"system_voice"},
                        "Unexpected bundled narrators")
                verify_client_entries(src)
            print(f"Verified audio-free {Path(src.filename).name}")


def verify(jar, serena=False):
    version = SERENA_VERSION if serena else VERSION
    resources = SERENA_RESOURCES if serena else RESOURCES
    with zipfile.ZipFile(jar.with_name(jar.stem + "-sources.jar")) as sources:
        require(not any(p.lower().endswith((".ogg", ".wav")) for p in sources.namelist()),
                "Recordings in sources archive")
    with zipfile.ZipFile(jar) as src:
        files = [p for p in src.namelist() if not p.endswith("/")]
        require(len(files) == len(set(files)) and src.testzip() is None, "Duplicate or damaged files")
        verify_client_entries(src)
        mod = json.loads(src.read("fabric.mod.json"))
        require(mod["id"] == "comprehensible-input" and mod["version"] == version
                and mod["environment"] == "client" and mod["depends"]["minecraft"] == "~26.4", "Wrong mod metadata")
        if serena:
            require(mod["name"] == "Mandarin Immersion", "Rebuild the renamed Serena mod before packaging")
        require(src.read("NOTICE.txt") == credits(serena).read_bytes(), "Missing credits")
        require(json.loads(src.read(ASSETS + "language/object-levels.json")) == dictionary(), "Unfiltered dictionary")
        history = ASSETS + "language/hsk-history.json"
        require(src.read(history) == (ROOT / "src/main/resources" / history).read_bytes(), "Outdated HSK guide")
        events = json.loads(src.read(ASSETS + "sounds.json"))
        ids = set()
        for rate, path in INDEX.items():
            require(src.read(ASSETS + path) == (resources / ASSETS / path).read_bytes(), "Mismatched voice index")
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
                require(data == (resources / name).read_bytes(), "Audio differs from release staging")
                continue
            allowed = (name in {"fabric.mod.json", "comprehensible-input.client.mixins.json", "NOTICE.txt",
                                "META-INF/MANIFEST.MF", "LICENSE_comprehensible-input"}
                       or re.fullmatch(r"com/plortinus/comprehensibleinput/(?:[a-z]+/)*[\w$]+\.class", name)
                       or name in {ASSETS + f for f in [*INDEX.values(), "sounds.json", "sentences.json", "icon.png"]}
                       or re.fullmatch(ASSETS + r"(lang|language)/[\w-]+\.json", name))
            require(allowed and b"/Users/" not in data and b"Downloads/HSK" not in data, "Unexpected content: " + name)
        print(f"Verified {len(ids)} recordings and {len(files)} public files in {jar.name}")


def write_mrpack(pack, manifest, jar):
    # ZipInfo's fixed timestamp keeps rebuilds independent of wall time and file mtimes.
    def entry(name):
        info = zipfile.ZipInfo(name)
        info.create_system = 3
        info.external_attr = 0o100644 << 16
        info.compress_type = zipfile.ZIP_DEFLATED
        return info

    embedded = "overrides/mods/" + jar.name
    with zipfile.ZipFile(pack, "w") as archive:
        archive.writestr(entry("modrinth.index.json"), json.dumps(manifest, ensure_ascii=False))
        with jar.open("rb") as source, archive.open(entry(embedded), "w") as target:
            shutil.copyfileobj(source, target)
    with zipfile.ZipFile(pack) as archive:
        require(archive.namelist() == ["modrinth.index.json", embedded]
                and json.loads(archive.read("modrinth.index.json")) == manifest, "Invalid Modrinth pack")
        with archive.open(embedded) as source:
            require(checksum(source) == digest(jar), "Modrinth pack contains a different JAR")


def bundle(serena=False):
    version = SERENA_VERSION if serena else VERSION
    # Keep the existing Gradle project and Fabric ID for upgrades. Only public filenames change.
    base = SERENA_BASENAME if serena else "comprehensible-input-" + version
    jar = BUILD / "libs" / f"comprehensible-input-{version}.jar"
    verify(jar, serena)
    out = ROOT / "out/releases" / version
    out.mkdir(parents=True, exist_ok=True)
    manifest = {"formatVersion": 1, "game": "minecraft", "versionId": version,
                "name": "Mandarin Immersion" if serena else "Comprehensible Input · Mandarin",
                "summary": "Hear your actions in Mandarin as you play. Replay what you missed, look up items with Tab and review with Anki. Offline audio for HSK 1–6 learners.",
                "files": [FABRIC_API], "dependencies": {"minecraft": "26.4", "fabric-loader": "0.20.1"}}
    dest = out / (base + ".jar")
    shutil.copyfile(jar, dest)
    pack = out / (base + ".mrpack")
    write_mrpack(pack, manifest, dest)
    sums = "".join(f"{digest(p)}  {p.name}\n" for p in (dest, pack))
    (out / "SHA256SUMS.txt").write_text(sums, encoding="utf-8")
    print(sums, end="")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("action", choices=["dictionary", "prepare", "restore", "bundle", "verify-default"])
    parser.add_argument("--jar", type=Path)
    parser.add_argument("--serena", action="store_true", help="Use the isolated Serena build and output")
    args = parser.parse_args()
    # Keep both historical "restore --jar" commands working. An explicit
    # --serena always requires the published Serena digest.
    if args.action == "restore" and args.jar and not args.serena:
        args.serena = digest(args.jar) == (TOOLS / "release.sha256").read_text().split()[0]
    resources = SERENA_RESOURCES if args.serena else RESOURCES
    if args.action == "verify-default":
        verify_default()
    elif args.action == "bundle":
        bundle(args.serena)
    elif args.action == "dictionary":
        basics(resources, args.serena)
    else:
        if (args.action == "restore" or args.serena) and not args.jar:
            parser.error("provide the pinned source JAR with --jar")
        BUILD.mkdir(exist_ok=True)
        require(not resources.is_symlink() and (not resources.exists() or resources.is_dir()),
                f"Check the existing resources path: {resources}")
        with tempfile.TemporaryDirectory(dir=BUILD) as directory:
            stage = Path(directory) / "assets-ready"
            basics(stage, args.serena)
            if args.action == "prepare":
                prepare(stage, args.jar if args.serena else None)
            else:
                restore(stage, args.jar, args.serena)
            resources.parent.mkdir(parents=True, exist_ok=True)
            previous = Path(directory) / "previous"
            if resources.exists():
                resources.rename(previous)
            try:
                stage.rename(resources)
            except OSError:
                if previous.is_dir():
                    previous.rename(resources)
                raise
