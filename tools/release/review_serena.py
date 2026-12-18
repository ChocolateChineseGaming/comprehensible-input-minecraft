"""Rank local Serena takes. Speech recognition flags possible errors for listening."""
import argparse
from collections import Counter, defaultdict
from functools import lru_cache
import hashlib
import itertools
import json
from pathlib import Path
import re

import numpy as np
from pypinyin import lazy_pinyin
from pypinyin.contrib.tone_convert import to_normal
from scipy import signal

from serena import HZ, WORK, key, load_wav, pace_intermediate, plan, read_take, sha


def save_json(path, value):
    tmp = path.with_suffix(".tmp")
    tmp.write_text(json.dumps(value, ensure_ascii=False, indent=2), encoding="utf-8")
    tmp.replace(path)


def recognizer(folder):
    import sherpa_onnx

    for name, checksum in (
            ("model.int8.onnx", "c71f0ce00bec95b07744e116345e33d8cbbe08cef896382cf907bf4b51a2cd51"),
            ("tokens.txt", "f449eb28dc567533d7fa59be34e2abca8784f771850c78a47fb731a31429a1dc")):
        with (folder / name).open("rb") as f:
            if hashlib.file_digest(f, "sha256").hexdigest() != checksum:
                raise ValueError(f"Unexpected SenseVoice file: {name}")
    return sherpa_onnx.OfflineRecognizer.from_sense_voice(
        model=str(folder / "model.int8.onnx"), tokens=str(folder / "tokens.txt"),
        language="zh", num_threads=2)


def normalized(text):
    return re.sub(r"[^\u3400-\u9fffA-Za-z0-9]", "", text).lower()


@lru_cache(maxsize=16384)
def syllables(text):
    return tuple(lazy_pinyin(normalized(text)))


def match(row, heard):
    # This screen cannot certify tones or the reading of a polyphonic character.
    if normalized(row["text"]) == normalized(heard):
        return "text"
    expected = tuple(to_normal(s.lower()) for s in row.get("pinyin", ())) or syllables(row["text"])
    if expected == syllables(heard):
        return "sounds"
    return "check"


def pitch_estimate(y):
    # Quality hint only. Use voiced windows to spot unusual pitch changes between takes.
    y = signal.resample_poly(y, 1, 3)
    samples = np.lib.stride_tricks.sliding_window_view(y, 360)[::100]
    samples = samples[np.mean(samples**2, axis=1) > 1.5e-4]
    if not len(samples):
        return 0
    windows = (samples - samples.mean(axis=1, keepdims=True)) * np.hanning(360)
    spec = np.fft.rfft(windows, n=720)
    corr = np.fft.irfft(np.abs(spec)**2, n=720)[:, :81]
    # Include the high end. Otherwise an unusually shrill 500 Hz sample
    # can pass as an ordinary 250 Hz one at twice the actual period.
    peaks = np.where((corr[:, 12:80] >= corr[:, 11:79]) & (corr[:, 12:80] > corr[:, 13:81]),
                     corr[:, 12:80], 0)
    voiced = (12 + np.argmax(peaks, axis=1))[np.max(peaks, axis=1) > .52 * corr[:, 0]]
    return int(np.median(8000 / voiced)) if len(voiced) else 0


def measure(row, y, rec):
    edges = np.flatnonzero(abs(y) > max(.0006, .012 * np.max(abs(y))))
    if len(edges) < 2:
        raise ValueError("Empty clip")
    duration = (edges[-1] - edges[0] + 1) / HZ
    n = len(row["text"].removesuffix("。"))
    x = signal.resample_poly(y, 2, 3).astype("float32")
    # Two amounts of silence reduce false alarms for names shorter than one second.
    heard = []
    for pad in ((2400, 4800), (6800, 9200)):
        stream = rec.create_stream()
        stream.accept_waveform(16000, np.pad(.72 * x / np.max(abs(x)), pad))
        rec.decode_stream(stream)
        heard.append(stream.result.text.strip())
        if match(row, heard[-1]) != "check":
            break
    return dict(heard=heard, match=match(row, heard[-1]), seconds=round(duration, 3),
                cps=round(n / duration, 3), pitch=pitch_estimate(y), pitch_version=2,
                gap=round(np.diff(edges).max() / HZ, 3))


def bounds(row):
    """Return a target and a review range for the duration of active speech in seconds."""
    word = not row["text"].endswith("。")
    slow = row["rate"] == 15
    n = len(row["text"].removesuffix("。"))
    if word and n == 1:
        return (.36, .55, .82) if slow else (.29, .46, .74)
    if word and n == 2:
        return (.58, .80, 1.10) if slow else (.43, .64, .93)
    if word:
        return (n/4.5, n/3.45, n/2.5) if slow else (n/5.6, n/4.2, n/3.0)
    if slow:
        return (n/4.65, n/3.85, n/2.95)
    return (n/6.1, n/5.0, n/3.8)


def grade(row, metrics):
    lo, ideal, hi = bounds(row)
    secs = metrics["seconds"]
    flags = []
    if metrics["match"] == "check":
        flags.append("pronunciation")
    if secs < lo:
        flags.append("fast")
    if secs > hi:
        flags.append("slow")
    if metrics["gap"] > .36:
        flags.append("pause")
    if not 165 <= metrics["pitch"] <= 290:
        flags.append("pitch")
    score = abs(np.log(secs / ideal)) + abs(metrics["pitch"] - 220) / 380
    score += 1.3 * len(flags) + 6 * ("pronunciation" in flags) + 3 * ("pause" in flags)
    # A stretched reading is a poor way to achieve separation between levels.
    # Treat a large outlier differently from a take just outside the target.
    score += min(6, 6 * max(0, lo / secs - 1, secs / hi - 1))
    score += min(3, max(0, 165 - metrics["pitch"], metrics["pitch"] - 290) / 28)
    return flags, round(float(score), 3)


def candidates(row, takes, cache, rec, rejected):
    options = []
    for take in takes:
        data = read_take(row, take)
        if data is None:
            continue
        digest = sha(data)
        if digest not in cache:
            cache[digest] = measure(row, load_wav(data), rec)
        metrics = cache[digest]
        # A newer pronunciation check can reuse the local transcript.
        metrics["match"] = match(row, metrics["heard"][-1])
        if metrics.get("pitch_version") != 2:
            metrics.update(pitch=pitch_estimate(load_wav(data)), pitch_version=2)
        flags, score = grade(row, metrics)
        if digest in rejected:
            flags.append("rejected")
            score += 100
        options.append(dict(take=take, sha256=digest, **metrics, score=score, flags=flags))
    return options


def choose(items, approved):
    # Consider the two speeds together. A long pause cannot make a good slow reading.
    options = []
    for item in items:
        fixed = approved.get(item["key"])
        takes = item["options"]
        if fixed is not None:
            takes = [t for t in takes if t["sha256"] == fixed]
            if not takes:
                raise ValueError("Missing or altered approved reading: " + item["text"])
        options.append(takes)

    def cost(pair):
        score = sum(t["score"] for t in pair)
        if len(pair) == 2 and pair[0]["seconds"] < 1.075 * pair[1]["seconds"]:
            score += 1.5 + 2 * max(0, 1 - pair[0]["seconds"] / pair[1]["seconds"])
        return score

    best = min(itertools.product(*options), key=cost)
    similar = len(best) == 2 and best[0]["seconds"] < 1.075 * best[1]["seconds"]
    for row, pick in zip(items, best):
        row["pick"] = pick
        row["review"] = [] if row["key"] in approved else pick["flags"] + (["separation"] if similar else [])


def review(folder):
    rec = recognizer(folder)
    cache_file = WORK / "checks.json"
    cache = json.loads(cache_file.read_text()) if cache_file.exists() else {}
    approved_file = WORK / "approved.json"
    approved = json.loads(approved_file.read_text()) if approved_file.exists() else {}
    rejected_file = WORK / "rejected.json"
    rejected = set(json.loads(rejected_file.read_text())) if rejected_file.exists() else set()
    if rejected.intersection(approved.values()):
        raise ValueError("A recording cannot be approved and rejected at the same time")
    takes = ["master", "reviewed"] + sorted(p.name for p in WORK.glob("take-*") if re.fullmatch("take-[0-9]+", p.name))
    pairs = defaultdict(list)
    report = []
    rows = plan()
    start = len(cache)
    for i, row in enumerate(rows):
        if (len(cache) - start) >= 100:
            save_json(cache_file, cache)
            print("Checked", len(cache), "audio files", flush=True)
            start = len(cache)
        options = candidates(row, takes, cache, rec, rejected)
        if not options:
            continue
        item = dict(i=i, key=key(row), **row, options=options)
        report.append(item)
        pairs[(row["text"], row["rate"] == 150)].append(item)
        if options[0]["take"] in ("master", "reviewed") and options[0]["sha256"] not in rejected:
            approved.setdefault(item["key"], options[0]["sha256"])
    save_json(cache_file, cache)
    for group in pairs.values():
        choose(sorted(group, key=lambda r: r["rate"]), approved)
    retry = [r["key"] for r in report if r["review"]]
    save_json(WORK / "quality.json", report)
    save_json(WORK / "retry.json", retry)
    choices = {r["key"]: {k: r["pick"][k] for k in ("take", "sha256")} for r in report}
    pace_intermediate(report, choices)
    save_json(WORK / "choices.json", choices)
    print(f"{len(report)}/{len(rows)} readings, {len(cache)} candidates, {len(retry)} for review")
    print(Counter(flag for r in report for flag in r["review"]))
    for rate in (15, 50, 150):
        clips = [r for r in report if r["rate"] == rate and r["text"].endswith("。")]
        if clips:
            print(rate, "sentence median", round(float(np.median([r["pick"]["cps"] for r in clips])), 2), "characters/s")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("asr", type=Path, help="Local SenseVoice directory")
    review(parser.parse_args().asr)
