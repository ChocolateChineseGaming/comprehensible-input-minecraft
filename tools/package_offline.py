"""Make a personal offline mod from the locally prepared narrator."""
import argparse
import hashlib
import json
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
import subprocess
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parents[1]
BUILD = ROOT / "build"
ASSETS = "assets/comprehensible-input/"


def convert(job):
    source, target = job
    if target.exists() and target.stat().st_mtime_ns >= source.stat().st_mtime_ns:
        return
    with tempfile.TemporaryDirectory(dir=target.parent) as tmp:
        result = Path(tmp) / "clip.ogg"
        subprocess.run(["ffmpeg", "-nostdin", "-loglevel", "error", "-i", str(source),
                        "-ac", "2", "-c:a", "vorbis", "-strict", "experimental", str(result)],
                       check=True, timeout=30)
        if not result.read_bytes().startswith(b"OggS"):
            raise ValueError(f"Invalid Ogg file for {source}")
        result.replace(target)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--convert-only", action="store_true", help="convert available clips while preparation is running")
    args = parser.parse_args()
    version = next(line.split("=", 1)[1] for line in (ROOT / "gradle.properties").read_text().splitlines()
                   if line.startswith("version="))
    jar = BUILD / "libs" / f"comprehensible-input-{version}-personal.jar"
    output = jar.with_name(jar.stem + "-offline.jar")
    manifest = json.loads((BUILD / "voice-manifest.json").read_text())
    normal = str(manifest["normalRate"])
    beginner = str(manifest["beginnerRate"])
    folder = BUILD / "offline-ogg"
    folder.mkdir(exist_ok=True)
    jobs = {}
    if "intermediateRate" not in manifest or not manifest["voices"]:
        raise ValueError("Rebuild the personal voice manifest with both learning levels.")
    packs = {normal: {}, beginner: {}, str(manifest["intermediateRate"]): {}}
    if len(packs) != 3:
        raise ValueError("Expected distinct Beginner, Intermediate and normal speeds.")
    missing = 0
    cache = (ROOT / "run/config/comprehensible-input/speech").resolve()
    for voice, rates in manifest["voices"].items():
        if rates.keys() != packs.keys() or not all(rates.values()):
            raise ValueError(f"Incomplete voice manifest for {voice}")
        for rate, lines in rates.items():
            index = packs[rate][voice] = {}
            for text, relative in lines.items():
                source = (ROOT / relative).resolve()
                if not source.is_relative_to(cache):
                    raise ValueError("Unexpected voice cache path")
                if not source.is_file():
                    missing += 1
                    continue
                # Preserve old sound IDs for saved cards. Slow readings have separate
                # IDs even for identical text, so a warm normal clip cannot replace one.
                identity = voice + "\n" + ("" if rate == normal else rate + "\n") + text
                key = "pack_" + hashlib.sha256(identity.encode()).hexdigest()[:32]
                index[text] = key
                jobs[key] = (source, folder / (key + ".ogg"))
    if missing and not args.convert_only:
        raise SystemExit(f"Still missing {missing} clips. Finish preparation before packaging.")
    print(f"Converting {len(jobs)} recordings, {missing} missing", flush=True)
    with ThreadPoolExecutor(2) as workers:
        for i, _ in enumerate(workers.map(convert, jobs.values()), 1):
            if i % 500 == 0:
                print(i, "converted", flush=True)
    if args.convert_only:
        return
    sound_file = ASSETS + "sounds.json"
    with tempfile.TemporaryDirectory(dir=BUILD) as tmp:
        result = Path(tmp) / output.name
        with zipfile.ZipFile(jar) as source, zipfile.ZipFile(result, "w", zipfile.ZIP_DEFLATED) as dest:
            sounds = json.loads(source.read(sound_file))
            if ASSETS + "offline.json" in source.namelist() or "axe_log_0" not in sounds:
                raise ValueError("Package a fresh -Ppersonal=true JAR with the original core recordings.")
            for name in source.namelist():
                if name != sound_file:
                    dest.writestr(name, source.read(name))
            for key, (_, ogg) in jobs.items():
                dest.write(ogg, ASSETS + "sounds/" + key + ".ogg", compress_type=zipfile.ZIP_STORED)
                sounds[key] = {"sounds": [{"name": "comprehensible-input:" + key}]}
            dest.writestr(sound_file, json.dumps(sounds))
            for rate, index in packs.items():
                filename = "offline.json" if rate == normal else f"offline-{rate}.json"
                dest.writestr(ASSETS + filename, json.dumps(index, ensure_ascii=False))
        with zipfile.ZipFile(result) as check:
            if check.testzip() is not None or len(check.namelist()) != len(set(check.namelist())):
                raise ValueError("Damaged personal archive or duplicated files")
            for key, event in sounds.items():
                if key == "system_voice":
                    continue
                if event["sounds"][0]["name"] != "comprehensible-input:" + key:
                    raise ValueError("Wrong sound event: " + key)
                with check.open(ASSETS + "sounds/" + key + ".ogg") as clip:
                    if clip.read(4) != b"OggS":
                        raise ValueError("Missing or invalid personal recording: " + key)
        result.replace(output)
    print(output)


if __name__ == "__main__":
    main()
