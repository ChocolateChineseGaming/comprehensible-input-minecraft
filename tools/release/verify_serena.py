"""Verify the shipped JAR and local listening library against each other, offline."""
import argparse
from collections import Counter, defaultdict
import io
import json
from pathlib import Path
from typing import NamedTuple
import zipfile

import numpy as np
import soundfile as sf

from package import ASSETS, INDEX, ROOT, SERENA_BASENAME, SERENA_VERSION, VOICE, digest, previous_ids, require, retained_ids
from serena import HZ, MASTERS, MODEL, REVISION, key, load_wav, plan, read_take, release_sentence, sha


class AudioCheck(NamedTuple):
    seconds: float
    active_span: float
    correlation: float
    audible_windows: int


def audible_windows(samples):
    """Count 10 ms windows above SpeechTiming's power floor, excluding silent gaps."""
    step = HZ // 100
    frames = np.pad(samples, (0, -len(samples) % step)).reshape(-1, step)
    power = np.mean(frames ** 2, axis=1)
    if len(samples) % step:
        power[-1] *= step / (len(samples) % step)
    return int(np.count_nonzero(power > power.max() * 10 ** -3.5))


def compare_audio(master, encoded):
    y = load_wav(master)
    ogg, hz = sf.read(io.BytesIO(encoded), dtype="float32")
    require(hz == HZ and y.shape == ogg.shape, "Changed audio duration or format")
    require(np.max(np.abs(ogg)) < 1 and np.isfinite(ogg).all(), "Clipped or invalid Ogg data")
    similarity = np.sum(y * ogg) / np.sqrt(np.sum(y ** 2) * np.sum(ogg ** 2))
    require(similarity >= .95, "Game audio and lossless take do not match")
    edges = np.flatnonzero(abs(ogg) > max(.0006, .012 * np.max(abs(ogg))))
    require(len(edges) > 1, "Silent recording")
    return AudioCheck(len(y) / HZ, (edges[-1] - edges[0] + 1) / HZ,
                      float(similarity), audible_windows(ogg))


def verify(reference, development=False):
    folder = ROOT / "build/libs" if development else ROOT / "out/releases" / SERENA_VERSION
    base = f"comprehensible-input-{SERENA_VERSION}" if development else SERENA_BASENAME
    jar = folder / (base + ".jar")
    artifacts = [reference, jar]
    if not development:
        pack = jar.with_suffix(".mrpack")
        with zipfile.ZipFile(pack) as z:
            require(z.read("overrides/mods/" + jar.name) == jar.read_bytes(), "JAR in modpack differs")
        artifacts.append(pack)
    original = previous_ids(reference)
    before = retained_ids(original)
    with zipfile.ZipFile(reference) as z:
        old = {sha(z.read(name)) for name in z.namelist() if name.endswith(".ogg")}

    script = plan()
    page = (MASTERS.parent / "Listen.html").read_text(encoding="utf-8")
    catalog = json.loads(page.split('id="library">', 1)[1].split("</script>", 1)[0])
    require(len(catalog) == len(script), "Listening library size mismatch")
    counts = Counter()
    speeds = defaultdict(list)
    durations = {}
    windows = {}
    hashes = set()
    encoded_hashes = set()
    correlations = []
    total = 0
    with zipfile.ZipFile(jar) as z:
        index = {(text, rate): asset for rate, path in INDEX.items()
                 for text, asset in json.loads(z.read(ASSETS + path))[VOICE].items()}
        require(before.items() <= index.items(), "An existing sentence sound ID changed or disappeared")
        require(all(release_sentence(text) for text, rate in index), "Found an isolated name or an exact time")
        require(len(index) == len(set(index.values())) == len(script), "Duplicate or missing reading")
        expected = {ASSETS + "sounds/" + asset + ".ogg" for asset in index.values()}
        require({name for name in z.namelist() if name.endswith(".ogg")} == expected, "Unexpected sound set")
        for row, item in zip(script, catalog, strict=True):
            text, rate = row["text"], row["rate"]
            require(item[:4] == [key(row), text, rate, row["pinyin"]], "Wrong listening entry for " + text)
            master = read_take(row, "master")
            require(master is not None, "Missing master for " + text)
            require(sha(master) not in hashes, "Repeated recording for " + text)
            hashes.add(sha(master))
            encoded = z.read(ASSETS + "sounds/" + index[text, rate] + ".ogg")
            encoded_hash = sha(encoded)
            require(encoded_hash not in old, "An old recording survived for " + text)
            require(encoded_hash not in encoded_hashes, "Duplicate game audio for " + text)
            encoded_hashes.add(encoded_hash)
            try:
                sound = compare_audio(master, encoded)
            except ValueError as exc:
                raise ValueError(f"{text} ({rate}): {exc}") from exc
            require(round(sound.seconds, 4) == item[4], "Wrong catalog duration for " + text)
            total += sound.seconds
            counts[rate] += 1
            correlations.append(sound.correlation)
            durations[text, rate] = sound.active_span
            windows[text, rate] = sound.audible_windows
            if text.endswith("。"):
                speeds[rate].append((len(text) - 1) / sound.active_span)
    ratios = {text: duration / durations[text, 50] for (text, rate), duration in durations.items()
              if rate == 15 and (text, 50) in durations}
    require(bool(ratios), "No matching Beginner and Intermediate readings to compare")
    require(all(v > 1 for v in ratios.values()), "Beginner speed inversion: " +
            str([t for t, ratio in ratios.items() if ratio <= 1]))
    # A pause can make a short word or phrase seem slower without stretching any syllables.
    voiced = {text: windows[text, 15] / windows[text, 50] for text in ratios}
    require(all(v > 1 for v in voiced.values()), "Check speech without pauses: " +
            str([t for t, ratio in voiced.items() if ratio <= 1]))
    medians = {rate: round(float(np.median(values)), 2) for rate, values in speeds.items()}
    require(medians[15] < medians[50], "Beginner sentences are faster than Intermediate")
    report = {
        "version": SERENA_VERSION, "model": MODEL, "revision": REVISION, "voice": "Serena",
        "sha256": {file.name: digest(file) for file in artifacts},
        "recordings": len(script), "differentTexts": len({r["text"] for r in script}),
        "recordingsByRate": dict(counts), "rates": {15: "Beginner", 50: "Intermediate", 150: "Classic"},
        "unchangedSoundIds": len(before), "retiredNamesAndQueries": len(original) - len(before),
        "newSoundIds": len(script) - len(before), "oldAudioReused": 0,
        "totalSeconds": round(total, 2), "minimumOggToWavCorrelation": round(min(correlations), 5),
        "medianSentenceCharactersPerActiveSecond": medians,
        "pairedBeginnerAndIntermediate": len(ratios), "beginnerLongerInAllPairs": True,
        "minimumPairedDurationRatio": round(min(ratios.values()), 3),
        "medianPairedDurationRatio": round(float(np.median(list(ratios.values()))), 3),
        "minimumPairedAudibleWindowRatio": round(min(voiced.values()), 3),
        "medianPairedAudibleWindowRatio": round(float(np.median(list(voiced.values()))), 3),
        "scope": "Audio integrity and timing. These checks do not certify every pronunciation."
    }
    data = json.dumps(report, indent=2, ensure_ascii=False)
    (MASTERS.parent / "Verification.json").write_text(data + "\n", encoding="utf-8")
    print(data)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--jar", type=Path, required=True, help="Original beta JAR")
    parser.add_argument("--development", action="store_true", help="Verify the development JAR without creating a modpack")
    args = parser.parse_args()
    verify(args.jar, args.development)
