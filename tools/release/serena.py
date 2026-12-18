"""Generate individual offline Serena takes from the game's exported readings."""
import argparse
import hashlib
import io
import json
import os
from pathlib import Path
import re
import subprocess
import time
import zipfile

import numpy as np
from scipy import signal
import soundfile as sf

ROOT = Path(__file__).resolve().parents[2]
WORK = ROOT / "build/serena"
MASTERS = ROOT / "out/serena-library/masters"
PLAN = ROOT / "build/release-readings.json"
PRIORITY = ROOT / "build/serena-readings.json"
MODEL = "mlx-community/Qwen3-TTS-12Hz-1.7B-CustomVoice-bf16"
REVISION = "52f4770fd9726457eae3d3b6aa92047a25a10776"
# Existing History and Anki entries use sound IDs minted with the first
# public Serena revision. A model upgrade invalidates the production cache
# while preserving those IDs for identical text, speed and pronunciation.
SOUND_NAMESPACE = "41d3337e8b7f2843a75841595fc14e4b9a7a4b96"
HZ = 24000
# Spoken Han characters per active second, calibrated for the HSK 4 playtest.
# The 50 in offline-50.json is a persistent lookup key, not an audio speed.
INTERMEDIATE_CPS = 4.55
# Known readings that can be ambiguous in short game terms. These characters
# are synthesis cues only, checked against each *individual* syllable and tone.
RETAKE_CUES = {
    ("砧", "zhēn"): "针", ("坯", "pī"): "批", ("校", "jiào"): "叫",
    ("栅", "shān"): "山", ("菌", "jùn"): "俊", ("旋", "xuàn"): "炫",
    ("框", "kuàng"): "矿", ("弹", "dàn"): "蛋", ("熟", "shú"): "孰",
    ("杉", "shān"): "山", ("甲", "jiǎ"): "钾", ("圆", "yuán"): "元",
    ("溺", "nì"): "逆",
}
PROMPTS = {
    "word": [
        "用平和、温柔的成年女声，标准普通话，慢一点，自然地读出这个词，语调平稳。",
        "用标准普通话，自然、平和、清晰地念出这个词。",
    ],
    "beginner": [
        "请用舒缓温和的语气说这句话，标准普通话，语速比较慢，发音自然连贯。",
        "请用温柔自然的标准普通话，放慢语速，慢慢说。像教刚学中文的朋友，每个词都清晰，语气平和。",
        "用标准普通话，像在和朋友聊天，语速放慢一些，每秒三个字左右。语气放松，吐字清晰连贯。",
    ],
    "normal": [
        "请用温柔自然的标准普通话，说话清晰，语速适中，像平常在和身边的朋友聊天。",
        "用清晰温和的普通话，慢一点点，自然地说。",
        "像在陪朋友玩游戏一样，用标准普通话，语气温和放松，语速稍缓，发音清晰连贯。",
    ],
}


def sha(data):
    return hashlib.sha256(data).hexdigest()


def validate_model(folder):
    expected = json.loads(Path(__file__).with_name("serena-model.json").read_text())
    for name, digest in expected.items():
        path = folder / name
        with path.open("rb") as stream:
            if hashlib.file_digest(stream, "sha256").hexdigest() != digest:
                raise ValueError(f"Unexpected {MODEL} file: {name}")


def _reading_hash(row, namespace):
    return sha(json.dumps([namespace, "serena", row["text"], row["rate"], row["pinyin"]]).encode())[:32]


def key(row):
    return _reading_hash(row, REVISION)


def sound_id(row):
    return "pack_" + _reading_hash(row, SOUND_NAMESPACE)


def release_sentence(text):
    """The game always punctuates full sentences. Words and exact clock cards use on-demand audio."""
    return text.endswith("。") and not re.fullmatch(
        r"现在是(?:凌晨|早上|上午|中午|下午|傍晚|晚上)[零一二两三四五六七八九十]+点(?:整|[零一二三四五六七八九十]+分)。",
        text)


def plan():
    legacy = json.loads((ROOT / "src/main/resources/assets/comprehensible-input/language/legacy-readings.json").read_text())
    inventory = {}
    for path in (PRIORITY, PLAN):
        rows = json.loads(path.read_text(encoding="utf-8"))
        if not rows or len({(r["text"], r["rate"]) for r in rows}) != len(rows):
            raise ValueError(f"Empty or duplicate readings in {path}")
        for r in rows:
            pair = r["text"], r["rate"]
            if not release_sentence(r["text"]):
                raise ValueError(f"Only complete sentences without exact clock times can be recorded: {pair}")
            replay = not r["pinyin"] and r["rate"] == 15 and r["text"] in legacy
            if (r["rate"] not in (15, 50, 150) or inventory.setdefault(pair, r) != r
                    or not replay and len(r["pinyin"]) != len(r["text"].removesuffix("。"))):
                raise ValueError(f"Conflicting or misaligned reading: {pair}")
    return list(inventory.values())


def load_wav(data):
    a, hz = sf.read(io.BytesIO(data), dtype="float32")
    if (hz != HZ or a.ndim != 1 or not 0.18 < len(a) / hz < 10
            or not np.isfinite(a).all() or not 0.03 < np.max(np.abs(a)) <= 1):
        raise ValueError("Invalid Serena recording")
    return a


def prepare(y):
    # Match the audition levels and preserve the original timing inside each line.
    edges = np.flatnonzero(abs(y) > .009 * np.max(abs(y)))
    if not len(edges) or not np.isfinite(y).all():
        raise ValueError("Invalid speech")
    start = max(edges[0] - round(.066 * HZ), 0)
    end = min(edges[-1] + round(.115 * HZ), len(y))
    a = y[start:end].copy()
    a[:48] *= np.linspace(0, 1, 48)
    a[-96:] *= np.linspace(1, 0, 96)
    high = signal.sosfilt(signal.butter(2, 70, "highpass", fs=HZ, output="sos"), a)
    block = HZ // 50
    levels = (high[:len(high) // block * block].reshape(-1, block) ** 2).mean(axis=1)
    active = levels[levels > np.max(levels) * .002]
    a *= min(.88 / max(abs(a)), .088 / np.sqrt(np.mean(active)))
    lead = max(0, round(.058 * HZ) - (edges[0] - start))
    tail = max(0, round(.118 * HZ) - (end - edges[-1]))
    return np.pad(a, (lead, tail))


def save(row, take, data, settings):
    load_wav(data)
    path = WORK / take / (key(row) + ".wav")
    path.parent.mkdir(parents=True, exist_ok=True)
    tmp = path.with_suffix(".tmp")
    tmp.write_bytes(data)
    tmp.replace(path)
    meta = dict(row, speaker="Serena", revision=REVISION, sha256=sha(data), settings=settings)
    tmp.write_text(json.dumps(meta, ensure_ascii=False, indent=2), encoding="utf-8")
    tmp.replace(path.with_suffix(".json"))


def read_take(row, take):
    if not re.fullmatch(r"reviewed|master|take-[0-9]+", take):
        raise ValueError(f"Unknown Serena take: {take}")
    path = (MASTERS if take == "master" else WORK / take) / (key(row) + ".wav")
    if not path.is_file() or not path.with_suffix(".json").is_file():
        return None
    meta = json.loads(path.with_suffix(".json").read_text(encoding="utf-8"))
    data = path.read_bytes()
    if (meta["speaker"] != "Serena" or meta["revision"] != REVISION or meta["sha256"] != sha(data)
            or any(meta[k] != row[k] for k in ("rate", "pinyin", "text"))):
        raise ValueError(f"Changed recording: {path}")
    return data


def selected(rows, previous):
    choices = json.loads((WORK / "choices.json").read_text())
    excluded = WORK / "rejected.json"
    rejected = set(json.loads(excluded.read_text())) if excluded.exists() else set()
    if set(choices) != {key(row) for row in rows}:
        raise ValueError("Incomplete Serena selection. Finish recording and review the current script.")
    result = []
    for row in rows:
        choice = choices[key(row)]
        if not {"take", "sha256"} <= choice.keys() <= {"take", "sha256", "tempo"}:
            raise ValueError("Invalid selection for " + row["text"])
        if choice["sha256"] in rejected:
            raise ValueError("Excluded Serena take for " + row["text"])
        asset = previous.get((row["text"], row["rate"]), sound_id(row))
        result.append(dict(row, id=asset, **choice))
    return result


def chosen_audio(row):
    data = read_take(row, row["take"])
    if data is None or sha(data) != row["sha256"]:
        raise ValueError("Missing or modified Serena take: " + row["text"])
    return data


def speech_lengths(audio):
    """Active span and voiced time. Silent pauses must not conceal a speed inversion."""
    edges = np.flatnonzero(abs(audio) > max(.0006, .012 * np.max(abs(audio))))
    if len(edges) < 2:
        raise ValueError("No speech detected")
    step = HZ // 100
    windows = np.pad(audio, (0, -len(audio) % step)).reshape(-1, step)
    power = np.mean(windows ** 2, axis=1)
    if len(audio) % step:
        power[-1] *= step / (len(audio) % step)
    voiced = np.count_nonzero(power > power.max() * 10 ** -3.5) / 100
    return (edges[-1] - edges[0] + 1) / HZ, voiced


def study_tempo(text, lengths, beginner=None):
    """Only slow rushed sentences. Leave short words and already measured speech alone."""
    if not text.endswith("。"):
        return 1
    speed = max(.84, INTERMEDIATE_CPS * lengths[0] / (len(text) - 1))
    if beginner:
        # Preserve a margin for the Beginner recording of the same words.
        speed = max(speed, *(1.055 * a / b for a, b in zip(lengths, beginner, strict=True)))
    return 1 if speed > .98 else round(float(speed), 4)


def pace_intermediate(rows, choices):
    """Apply the HSK 4 target once when selecting takes, before encoding for Minecraft and Anki."""
    first = {r["text"]: r for r in rows if r["rate"] == 15}
    for row in rows:
        if row["rate"] != 50 or not row["text"].endswith("。"):
            continue
        choice = choices[key(row)]
        if "tempo" in choice:
            continue
        if choice["take"] == "master":
            meta = json.loads((MASTERS / (key(row) + ".json")).read_text(encoding="utf-8"))
            if meta["settings"].get("intermediate_cps") == INTERMEDIATE_CPS:
                continue
        lengths = speech_lengths(load_wav(chosen_audio(dict(row, **choice))))
        slow = first.get(row["text"])
        baseline = speech_lengths(load_wav(playback(dict(slow, **choices[key(slow)])))) if slow else None
        tempo = study_tempo(row["text"], lengths, baseline)
        if tempo < 1:
            choice["tempo"] = tempo


def playback(row):
    data = chosen_audio(row)
    # A very short name may need a small, pitch-preserving adjustment between levels.
    tempo = row.get("tempo", 1)
    if tempo == 1:
        return data
    if not .84 <= tempo <= 1.12:
        raise ValueError("Re-record instead of stretching this take")
    args = ["ffmpeg", "-v", "error", "-i", "pipe:0", "-af", f"atempo={tempo}", "-f", "f32le", "pipe:1"]
    result = subprocess.run(args, input=data, stdout=subprocess.PIPE, check=True, timeout=15)
    audio = np.frombuffer(result.stdout, dtype="<f4")
    f = io.BytesIO()
    sf.write(f, audio, HZ, format="WAV", subtype="PCM_16")
    return f.getvalue()


def encode(row, clip):
    audio = load_wav(playback(row))
    sf.write(clip, audio, HZ, format="OGG", subtype="VORBIS", compression_level=.32)


def archive(rows):
    # Preserve the selected lossless takes across Gradle clean. Changed text, pinyin
    # or rate creates a different key, so future exports synthesize only new material.
    MASTERS.mkdir(parents=True, exist_ok=True)
    index = []
    choices = json.loads((WORK / "choices.json").read_text())
    approved_file = WORK / "approved.json"
    approved = json.loads(approved_file.read_text()) if approved_file.is_file() else {}
    for row in selected(rows, {}):
        data = playback(row)
        seconds = round(len(load_wav(data)) / HZ, 4)
        index.append([key(row), row["text"], row["rate"], row["pinyin"], seconds])
        if row["take"] == "master" and row.get("tempo", 1) == 1:
            continue
        origin = MASTERS if row["take"] == "master" else WORK / row["take"]
        meta = json.loads((origin / (key(row) + ".json")).read_text(encoding="utf-8"))
        meta["sha256"] = sha(data)
        meta["settings"]["tempo"] = row.get("tempo", 1)
        if row["rate"] == 50 and row["text"].endswith("。"):
            meta["settings"]["intermediate_cps"] = INTERMEDIATE_CPS
        for ext, raw in ((".wav", data), (".json", json.dumps(meta, ensure_ascii=False, indent=2).encode())):
            path = MASTERS / (key(row) + ext)
            tmp = path.with_suffix(".tmp")
            tmp.write_bytes(raw)
            tmp.replace(path)
        # A pitch-preserving adjustment can replace an older master in place.
        # Subsequent builds should consume these exact bytes without slowing them again.
        choices[key(row)] = dict(take="master", sha256=meta["sha256"])
        if approved.get(key(row)) == row["sha256"]:
            approved[key(row)] = meta["sha256"]
    for path, data in [(WORK / "choices.json", choices), (approved_file, approved)]:
        if path == approved_file and not path.is_file():
            continue
        temp = path.with_suffix(".tmp")
        temp.write_text(json.dumps(data, indent=2), encoding="utf-8")
        temp.replace(path)
    template = Path(__file__).with_name("listen_serena.html").read_text(encoding="utf-8")
    library = json.dumps(index, ensure_ascii=False, separators=(",", ":")).replace("<", "\\u003c")
    (MASTERS.parent / "Listen.html").write_text(template.replace("##LIBRARY##", library), encoding="utf-8")
    print(f"Archived {len(rows)} Serena recordings in {MASTERS}")


def import_reviewed(archive, rows):
    # Only use the reviewed Serena set. The wording experiment has no matching event.
    with zipfile.ZipFile(archive) as z:
        manifest = json.loads(z.read("manifest.json"))
        if (manifest["model"], manifest["revision"], manifest["speaker"]) != (MODEL, REVISION, "Serena"):
            raise ValueError("Wrong voice or model")
        for clip in manifest["clips"]:
            group = clip["category"]
            if group not in ("Hotbar", "HSK 1-3", "HSK 4-6", "Missing audio"):
                continue
            matches = [r for r in rows if r["text"] == clip["zh"] and r["pinyin"] == clip["pinyin"]
                       and (group == "Missing audio" or r["rate"] == (50 if group == "HSK 4-6" else 15))]
            if len(matches) != 1:
                raise ValueError("Ambiguous or stale audition: " + clip["zh"])
            data = z.read(clip["file"])
            if sha(data) != clip["sha256"]:
                raise ValueError("Bad audition digest: " + clip["id"])
            save(matches[0], "reviewed", data, {k: clip[k] for k in ("seed", "instruct", "temperature", "tts_input")})


def settings(row, take, flags=()):
    text = row["text"].removesuffix("。")
    # Cue exact homophones for known misreadings only if the expected tone
    # matches. The game's captions, IDs and Anki text always keep the original.
    if take and row["pinyin"]:
        text = "".join(RETAKE_CUES.get((ch, py.lower()), ch)
                       for ch, py in zip(text, row["pinyin"], strict=True))
        if take % 2:
            text = (text.replace("哞菇", "哞 菇").replace("刷怪蛋", " 刷怪蛋")
                    .replace("金合欢", "金合欢 ").replace("云山木", "云山 木").strip())
    word = not row["text"].endswith("。")
    beginner = row["rate"] == 15
    category = "word" if word else "beginner" if beginner else "normal"
    choices = PROMPTS[category]
    prompt = choices[(take + (word and not beginner)) % len(choices)]
    faster = "slow" in flags or "pause" in flags or ("separation" in flags and not beginner and "fast" not in flags)
    slower = "fast" in flags or ("separation" in flags and beginner)
    if faster:
        prompt = ("用温和的标准普通话，像在聊天一样，按正常语速清晰、连贯地说出这个词，不要停顿。" if word
                  else "请自然、连贯地说这句话，语速适中，用清晰平和的标准普通话。")
    elif slower:
        prompt = ("用温柔平和的标准普通话，慢慢地、清楚地念出这个词，语调平稳自然。" if word
                  else PROMPTS[category][1 + (take - 1) % 2])
    # A second retry can land between a drawn-out first take and a rushed second
    # one. Use conversational instructions even for short isolated words.
    if take >= 2 and take % 2 == 0:
        if word:
            prompt = ("用自然温和的标准普通话，像说话一样流畅地说，语速稍快。" if faster else
                      "用成熟平和的女声，自然地说标准普通话，语速稍慢。" if slower else
                      "温和沉稳的成年女声，用自然、清晰的标准普通话说话。")
        elif faster and beginner:
            prompt = PROMPTS["beginner"][0]
        elif "pitch" in flags and not faster and not slower:
            prompt = "温和沉稳的成年女声，用标准普通话轻松自然地说话，语气平和。"
    if take >= 3 and take % 3 == 0:
        pace = "自然流畅" if faster or not beginner and not slower else "稍慢但连贯"
        prompt = f"请用温柔沉稳的成年女声，标准普通话，语气平和，音调偏低，语速{pace}，发音清楚。"
    if take >= 5 and "潜影盒" in row["text"] and "关" in row["text"]:
        # A frequent misreading was 牵引盒 (qiān yǐn hé). Keep the final nasal in 影.
        text = text.replace("潜影盒", ("前影盒", "潜影 盒", "前影 盒")[take % 3])
        prompt += "潜读 qián，影读 yǐng，注意后鼻音。"
    if take >= 6 and "哞菇" in row["text"]:
        # Avoid the more frequent 蘑菇 (mó gu) in sentences about mooshrooms.
        text = row["text"].removesuffix("。").replace("哞菇", ("哞 姑", "哞咕", "哞 菇")[take % 3])
        prompt = "温和清楚地用标准普通话朗读，哞读 mōu，菇读 gū。语速稍慢，连贯自然。"
        if "砍" in row["text"]:
            prompt = prompt.replace("哞读", "砍是第三声，哞读")
    return dict(seed=int(sha(f"{key(row)}/{take}".encode())[:8], 16), instruct=prompt,
                temperature=(.55, .60, .65)[take % 3], tts_input=text + "。")


def synthesize(model, params):
    kwargs = dict(temperature=params[0]["temperature"], top_p=.9, top_k=40, repetition_penalty=1.05,
                  max_tokens=92, stream=False, verbose=False)
    if len(params) == 1:
        results = model.generate_custom_voice(text=params[0]["tts_input"], speaker="serena",
                                              language="chinese", instruct=params[0]["instruct"], **kwargs)
        return [np.concatenate([np.asarray(x.audio, dtype="float32").ravel() for x in results])]
    # Batched completions arrive in arbitrary order. Never rely on arrival order
    # when associating a wave with its words.
    results = model.batch_generate(texts=[p["tts_input"] for p in params], voices=["serena"] * len(params),
                                   instructs=[p["instruct"] for p in params], lang_code="chinese", **kwargs)
    waves = [None] * len(params)
    for event in results:
        i = event.sequence_idx
        if not 0 <= i < len(params) or event.sample_rate != HZ or waves[i] is not None:
            raise ValueError(f"Unexpected audio for sequence {i}")
        waves[i] = np.asarray(event.audio, dtype="float32").ravel().copy()
    if any(x is None for x in waves):
        raise ValueError("Missing sequence in Serena batch")
    return waves


def record(folder, rows, take, batch_size):
    os.environ.update(HF_HUB_OFFLINE="1", TRANSFORMERS_OFFLINE="1", HF_HUB_DISABLE_TELEMETRY="1")
    import mlx.core as mx
    from mlx_audio.tts.utils import load_model

    validate_model(folder)
    mx.set_cache_limit(512 * 1024**2)
    model = load_model(str(folder.resolve()))
    if "serena" not in model.supported_speakers or model.sample_rate != HZ:
        raise ValueError("Serena voice unavailable")
    start = time.monotonic()
    flags = {}
    if take and (WORK / "quality.json").is_file():
        flags = {r["key"]: r["review"] for r in json.loads((WORK / "quality.json").read_text())}
    if batch_size > 1:
        rows = sorted(rows, key=lambda r: (r["rate"], r["text"].endswith("。"), len(r["text"])))
    failed = []
    for pos in range(0, len(rows), batch_size):
        batch = rows[pos:pos + batch_size]
        params = [settings(row, take, flags.get(key(row), ())) for row in batch]
        if len(batch) > 1:
            members = [key(row) for row in batch]
            seed = int(sha(json.dumps([members, take]).encode())[:8], 16)
            for idx, info in enumerate(params):
                info.update(seed=seed, sequence=idx, batch=members)
        mx.random.seed(params[0]["seed"])
        for row, info, y in zip(batch, params, synthesize(model, params), strict=True):
            try:
                audio = prepare(y)
                f = io.BytesIO()
                sf.write(f, audio, HZ, format="WAV", subtype="PCM_16")
                save(row, f"take-{take}", f.getvalue(), info)
            except ValueError as exc:
                print(f"RETRY {key(row)} {row['text']}: {exc}", flush=True)
                failed.append(key(row))
        n = pos + len(batch)
        if n % 5 == 0 or pos == 0 or n == len(rows):
            print(f"{n}/{len(rows)}  {time.monotonic()-start:.1f}s  {batch[-1]['text']}", flush=True)
            mx.clear_cache()
    if failed:
        raise ValueError(f"{len(failed)} incomplete recordings. Rerun to retry.")


def read_keys(path):
    raw = path.read_text(encoding="utf-8-sig")
    # Also accept the listening page's tab-separated export.
    keys = (json.loads(raw) if raw.lstrip().startswith("[") else
            [line.split("\t")[-1] for line in raw.splitlines() if line.strip()])
    if not all(isinstance(k, str) and re.fullmatch("[0-9a-f]{32}", k) for k in keys):
        raise ValueError("Invalid Serena reading keys")
    return set(keys)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--model", type=Path)
    parser.add_argument("--audition", type=Path, help="Local ZIP of previously reviewed Serena samples")
    parser.add_argument("--take", type=int, default=0)
    parser.add_argument("--only", type=Path, help="JSON key array or a retake list from Listen.html")
    parser.add_argument("--batch-size", type=int, choices=range(1, 13), default=1)
    parser.add_argument("--archive", action="store_true", help="Save checked WAV masters outside build/")
    args = parser.parse_args()
    if args.take < 0:
        parser.error("Take number must be non-negative")
    rows = plan()
    if args.archive:
        archive(rows)
        raise SystemExit(0)
    if args.audition:
        import_reviewed(args.audition, rows)
    if args.only:
        which = read_keys(args.only)
        rows = [r for r in rows if key(r) in which]
        if len(rows) != len(which):
            parser.error("Unknown reading keys")
    need = [r for r in rows if (args.only or read_take(r, "master") is None and read_take(r, "reviewed") is None)
            and read_take(r, f"take-{args.take}") is None]
    print(f"{len(rows) - len(need)} cached, {len(need)} to record", flush=True)
    if need and args.model:
        record(args.model, need, args.take, args.batch_size)
