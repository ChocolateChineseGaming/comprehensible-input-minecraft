"""Synthesize public, portable Mandarin audio from the graded captions, offline."""
import argparse
from functools import lru_cache
import hashlib
import json
from pathlib import Path
import subprocess
import time

import jieba
from misaki.zh_frontend import ZH_MAP
import numpy as np
from pypinyin import lazy_pinyin, Style
from pypinyin.contrib.tone_convert import to_initials, to_finals_tone3
import soundfile as sf

ROOT = Path(__file__).resolve().parents[2]
BUILD = ROOT / "build"
MODEL = {
    "model.safetensors": "df2d523f2479c6864c7c2f079e2f4b2a50a8b6b5b45b444f85c09391e509d8a4",
    "config.json": "bc333efa5ce4ceff433c8c8e5d027a1eca0166001e4e4a62bea2d26ff7a46890",
    "zm_010.bin": "73b088f7e0dc47adca4d6a642ee68843df90ff56ec2800c29d96609989d6de0a",
}
SPEED = {15: 0.82, 50: 0.95, 150: 1.0}
HZ = 24000
# Short utterances can acquire extra syllables. Read these in the context
# "我捡到了..." and keep only the final noun. Each offset (ms) preserves its
# onset relative to Kokoro's duration alignment, reviewed by ear.
ONSET_MS = {
    "花": 77, "船": 85, "地图": 65, "书": 93, "纸": 73, "床": 85, "土": 92,
    "钟": 63, "门": 63, "墙": 99, "箭": 72, "弓": 54, "碗": 135, "灯": 77,
    "菌": 92, "弩": 88, "蕨": 92, "冰": 69, "画": 80, "鞍": 115, "草": 95,
    "糖": 85, "线": 99,
}


@lru_cache(maxsize=None)
def syllable(py):
    if py in ("T", "N"):
        return {"T": "tˈi", "N": "ˈɛn"}[py]
    py = py.lower()
    initial = to_initials(py, strict=True)
    final = to_finals_tone3(py, strict=True, neutral_tone_with_five=True)
    vowel, tone = final[:-1], final[-1]
    if vowel == "i" and initial in ("z", "c", "s"):
        vowel = "ii"
    if vowel == "i" and initial in ("zh", "ch", "sh", "r"):
        vowel = "iii"
    return (ZH_MAP[initial] if initial else "") + ZH_MAP[vowel] + tone


def phonemes(row):
    text = row["text"].removesuffix("。")
    # Only the historical, replay-only inventory lacks annotated readings.
    pinyin = row["pinyin"] or lazy_pinyin(text, style=Style.TONE)
    if len(text) != len(pinyin):
        raise ValueError(f"Unaligned text: {row}")
    parts = [syllable(py) for py in pinyin]
    # Retain lexical tones on the card, apply third-tone sandhi in speech.
    for i, current in enumerate(parts[:-1]):
        if current.endswith("3") and parts[i + 1].endswith("3"):
            parts[i] = current[:-1] + "2"
    offset, words = 0, []
    for word in jieba.lcut(text):
        words.append("".join(parts[offset:offset + len(word)]))
        offset += len(word)
    return "/".join(words) + "."


def trim(samples):
    # Keep a short lead-in for soft consonants, without the model's long pauses.
    if not np.isfinite(samples).all() or len(samples) < HZ // 5:
        raise ValueError("Invalid audio")
    edges = np.flatnonzero(np.abs(samples) > 0.003)
    if not len(edges):
        raise ValueError("Silent audio")
    audio = samples[max(0, edges[0] - 1440):edges[-1] + 2400].copy()
    if not HZ * 0.19 < len(audio) < HZ * 10:
        raise ValueError(f"Unexpected clip length {len(audio)}")
    ramp = np.linspace(0, 1, 180)
    audio[:180] *= ramp
    audio[-180:] *= ramp[::-1]
    gain = min(0.82 / np.abs(audio).max(), 0.085 / np.sqrt(np.mean(audio**2)))
    return audio * gain


def tempo(samples, rate):
    # Slowing Kokoro's duration predictor can add a vowel to a short Mandarin
    # sentence. Change tempo after synthesis so all levels retain the same tones.
    if SPEED[rate] == 1:
        return samples
    result = subprocess.run(
        ["ffmpeg", "-v", "error", "-f", "f32le", "-ar", str(HZ), "-ac", "1",
         "-i", "pipe:0", "-af", f"atempo={SPEED[rate]}", "-f", "f32le", "pipe:1"],
        input=samples.astype("<f4").tobytes(), stdout=subprocess.PIPE, check=True, timeout=15)
    return np.frombuffer(result.stdout, dtype="<f4")


def noun_only(samples, boundary, text):
    word = samples[boundary - round(HZ * ONSET_MS[text] / 1000):].copy()
    word[:288] *= np.linspace(0, 1, 288)
    return np.pad(word, (2400, 0))


def clip_id(text, rate, phones):
    method = "context-" + str(ONSET_MS[text]) if text in ONSET_MS else "tempo"
    signature = f"zm_010/{method}/{SPEED[rate]}/{phones}"
    return "pack_" + hashlib.sha256(signature.encode()).hexdigest()[:32]


def save_clip(dest, samples, rate):
    audio = trim(tempo(samples, rate))
    tmp = dest.with_suffix(".tmp")
    sf.write(tmp, audio, HZ, format="OGG", subtype="VORBIS", compression_level=0.55)
    tmp.replace(dest)
    return len(audio) / HZ


def generate(folder, output):
    import mlx.core as mx
    from mlx_audio.tts.models.kokoro.kokoro import Model, ModelConfig

    mx.set_cache_limit(256 * 1024**2)
    for name, digest in MODEL.items():
        if hashlib.sha256((folder / name).read_bytes()).hexdigest() != digest:
            raise ValueError("Model checksum failed: " + name)
    model = Model(ModelConfig.from_dict(json.loads((folder / "config.json").read_text())))
    model.load_weights(list(mx.load(str(folder / "model.safetensors")).items()))
    model.eval()
    voice = np.fromfile(folder / "zm_010.bin", dtype=np.float32).reshape(-1, 256)
    rows = json.loads((BUILD / "release-readings.json").read_text())
    output.mkdir(parents=True, exist_ok=True)
    for row in rows:
        phones = phonemes(row)
        if set(phones) - set(model.vocab):
            raise ValueError(f"Unsupported phonemes: {phones}")
        row["phones"] = phones
        row["id"] = clip_id(row["text"], row["rate"], phones)
    (output / "index.json").write_text(json.dumps(rows, ensure_ascii=False))
    print(f"Preparing {len(rows)} readings", flush=True)
    start = time.monotonic()
    @lru_cache(maxsize=1800)
    def speak(text, phones):
        if text in ONSET_MS:
            prefix = phonemes({"text": "我捡到了", "pinyin": ["wǒ", "jiǎn", "dào", "le"]})[:-1] + "/"
            full = prefix + phones
            style = mx.array(voice[[len(full) - 1]])
            sample = model(full, style, speed=0.99, return_output=True)
            audio = np.array(sample.audio).reshape(-1)
            spans = sample.pred_dur.tolist()
            boundary = round(len(audio) * sum(spans[:len(prefix) + 1]) / sum(spans))
            return noun_only(audio, boundary, text)
        style = mx.array(voice[[len(phones) - 1]])
        return np.array(model(phones, style, speed=1.0)).reshape(-1)

    for n, row in enumerate(rows, 1):
        dest = output / (row["id"] + ".ogg")
        if dest.exists():
            continue
        seconds = save_clip(dest, speak(row["text"], row["phones"]), row["rate"])
        if n <= 8 or n % 100 == 0:
            print(f"{n}/{len(rows)}   {time.monotonic()-start:.1f}s   {row['text']}   {seconds:.2f}s", flush=True)
        if n % 50 == 0:
            mx.clear_cache()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("model", type=Path)
    parser.add_argument("--output", type=Path, default=BUILD / "portable-speech")
    args = parser.parse_args()
    generate(args.model, args.output)
