"""Build the offline History annotations from the project's reviewed frames and local HSK 2025 data."""
import argparse
import csv
import json
from pathlib import Path

from hsk_review import DESIGN, GAME, check, entries_for, read, read_source, review_fixed

OUTPUT = GAME / "language/hsk-history.json"

# Local syllabus indexes, with short English teaching cues. Only the focus of a
# frame is graded. An object's word level never moves the frame up a band.
FOCUS = {
    "1.7": "Separable verbs",
    "1.15": "Degree with 很",
    "1.20": "Negation with 没",
    "1.21": "Location with 在",
    "1.22": "With someone · 和",
    "1.24": "Description with 的",
    "1.34": "Location after a noun",
    "1.39": "Quantity before a noun",
    "1.41": "Brief action · 一下",
    "1.42": "Verb as predicate",
    "1.43": "Adjective as predicate",
    "1.52": "Identification with 是",
    "1.53": "Possession with 有",
    "1.55": "Location + 有 + quantity + noun",
    "1.57": "Using a tool · 用",
    "1.60": "Parallel phrases with 也",
    "1.62": "Completed action · 了",
    "1.63": "Change of state · 了",
    "1.64": "Action in progress",
    "1.65": "Action in progress · 在 … 呢",
    "1.70": "Telling time · 点 / 分",
    "2.5": "Separable verbs",
    "2.16": "Action in progress · 正",
    "2.22": "Direction with 往",
    "2.23": "Starting point with 从",
    "2.24": "Who or what the action involves · 给",
    "2.26": "With someone · 跟",
    "2.34": "Verb + complement",
    "2.45": "The affected thing as the subject",
    "2.48": "Result after a verb",
    "2.50": "Direction after a verb",
    "2.51": "Two-part direction after a verb",
    "2.58": "Describing a feature with 是",
    "2.60": "Location + verb + 着 + noun",
    "2.72": "Continuing state · 着",
    "2.76": "Approximate quantity · 几",
    "3.57": "Result after a verb",
    "3.58": "Result after a verb",
    "3.69": "把 + object + verb + complement",
    "4.56": "把 + object + verb + 了",
}
MARKERS = {"1.64": {"在", "正在"}, "2.48": {"完", "好"},
           "3.57": {"到", "住", "上"}, "3.58": {"出", "起", "下"}}
# Extra checks beyond the indexes already pinned in scenes.json.
ANCHORS = {"1.7": "说话", "1.22": "和1", "1.41": "动量补语", "1.53": "领有", "1.70": "钟点",
           "1.55": "处所+有+数量短语+名词", "2.60": "处所+动词+着",
           "2.23": "从2", "2.26": "跟1", "2.34": "动补短语", "2.45": "受事主语",
           "2.50": "进/出", "2.76": "表示概数"}
# These tokens have more than one entry or a different band for a different use.
# In this set 喂 is always a verb, 地 is land, and 种 means to plant.
SENSES = {
    "本": [10, 1, "量"],  # 一本书
    "一下": [259, 1, "数量"],  # 我刺了一下, one brief action
    "支": [3503, 5, "量"],  # 一支箭
    "中": [5320, 6, "动"], "乘": [1076, 4, "动"], "从": [324, 2, "介"],
    "倒": [1127, 4, "动"], "划": [2489, 5, "动"], "和": [77, 1, "介"],
    "喂": [3183, 5, "动"], "回": [81, 1, "动"], "地": [589, 3, "名"],
    "好": [72, 1, "形"], "对": [43, 4, "动"], "打": [327, 2, "动"],
    "死": [1703, 4, "动"], "种": [1957, 4, "动"], "调": [3118, 5, "动"],
    "两": [111, 1, "数"], "分": [55, 1, "量"], "点": [33, 1, "量"],
    "节": [703, 3, "量"],  # 一节竹子 / 甘蔗, classifier list 3.12
    "条": [443, 2, "量"],  # 一条鱼
    "空": [1437, 4, "形"],  # kōng, the hunger bar is empty
    "那": [131, 1, "代"],  # 那桶水
    "跟": [344, 2, "介"],  # 跟村民说话
    "多": [45, 2, "动"],  # 这里多了一块耕地
}
EVERYDAY = set("去掉 界面 鱼竿 上岸 下水 施肥 滑翔 音高 钓 鱼线 驯服 树皮 堆肥 上弦 奶 浆果 甜菜 盔甲 藤 锹 土径 皮裤 干草 落叶 枯叶 对调 可可".split())
GAME_TERMS = set("方块 重生点 附魔 草床 下界 主世界 末地 重生 物品栏 准星 坐骑 副手 经验瓶 岩浆 配方书 交易界面 不祥之瓶里的液体 羊毛块 经验值 饥饿条 石英矿 矛".split())
# A few short forms are specific to an action and have no corresponding item.
NOUNS = set(("皮裤 下界石英矿 石英矿 瓶子 干草 落叶 枯叶 不祥之瓶里的液体 交易界面 奶 岩浆 沙 浆果 烟花 煤 煤矿 牛奶 甜菜 盔甲 红石矿 "
             "经验瓶 绿宝石矿 背包 藤 蜂蜜 配方书 金矿 钻石矿 铁矿 铜矿 青金石矿 可可").split())
EXTRA = set("一些 这 那 点 分 整".split()) | set("几零一二两三四五六七八九十百千")
# The recorded phrase 剥掉树皮 uses bō. The standalone HSK entry is bāo.
# Keep this use separate even though the Hanzi match.
UNLISTED_READINGS = {"剥": "bō"}


def frames():
    result = {}
    for filename in ("fixed.tsv", "history-grammar.tsv"):
        with (DESIGN / filename).open(encoding="utf-8") as src:
            for row in csv.DictReader(src, delimiter="\t"):
                parts = row["tokens"].split()
                key = "".join(parts)
                check(key not in result and parts.count("*") <= 1, f"Duplicate or invalid frame {key}")
                refs = row["patterns"].split()
                check(all(s in FOCUS for s in refs), f"Missing English grammar cue for {refs}")
                # When two points have the same band, keep the first reviewed focus.
                ref = max(refs, key=lambda s: int(s.split(".")[0]))
                result[key] = (ref, parts)
    return result


def frame(ref, parts):
    row = dict(focus=ref, tokens=parts)
    if ref in MARKERS:
        markers = MARKERS[ref].intersection(parts)
        # 坐到坐垫上了: 到 follows the verb, 上 is a locative after the noun.
        if ref == "3.57" and parts[-4:] == ["到", "坐垫", "上", "了"]:
            markers.discard("上")
        check(len(markers) == 1, f"Review grammar marker in {parts}")
        row["marker"] = markers.pop()
    return row


def build(folder):
    if (folder / "New HSK (2025)").is_dir():
        folder = folder / "New HSK (2025)"
    design = read(DESIGN / "scenes.json")
    words, grammar, _, classifiers = read_source(folder, design)
    review_fixed(words, grammar, design, read(GAME / "sentences.json"))
    for ref, anchor in ANCHORS.items():
        level, index = ref.split(".")
        row = read(folder / f"HSK Grammar/json/HSK {level}.json")[int(index) - 1]
        check(anchor in " ".join(row.values()), f"Review grammar index {ref}")
    check(FOCUS.keys() <= (grammar.keys() | ANCHORS.keys()), "Unverified grammar cue")
    dictionary = read(DESIGN / "object-levels.json")
    check(dictionary["edition"] == design["edition"], "Mixed HSK editions")
    terms = dictionary["terms"]
    senses = design["senses"] | SENSES
    rules = frames()
    used = {t for _, parts in rules.values() for t in parts} - {"*"}
    lexicon = {}
    for token in sorted((used | NOUNS | EXTRA | EVERYDAY | GAME_TERMS) - terms.keys()):
        matches = entries_for(token, words, senses)
        if token in UNLISTED_READINGS:
            check(matches and all(e["reading"] != UNLISTED_READINGS[token] for e in matches),
                  f"Review alternate pronunciation {token}")
            lexicon[token] = dict(track="unlisted")
        elif matches:
            check(len(matches) == 1, f"Choose a word sense for {token}: {matches}")
            row = matches[0]
            lexicon[token] = dict(track="hsk", level=row["level"])
        else:
            category = design["extensions"].get(token, {}).get("category")
            if token in GAME_TERMS:
                category = "game"
            if token in EVERYDAY:
                category = "everyday"
            check(category in ("everyday", "game"), f"Review unlisted term {token}")
            lexicon[token] = dict(track=category)

    measures = {}
    # Keep measures used by older saved sentences, including 粒 for seeds and nuggets.
    for token in sorted(set(read(GAME / "language/classifiers.json")) | set("盏朵口桶粒")):
        refs = classifiers.get(token, [])
        # A grammatical classifier use can come later than the noun (e.g. 头).
        matches = [e for e in words.get(token, []) if "量" in e["pos"]]
        if refs:
            level = refs[0].split(".")[0]
            matches = [e for e in words.get(token, []) if e["level"] == level and
                       ("量" in e["pos"] or token == "碗")]
        if token == "面" and not refs:
            # Entry 403 is a suffix first. The classifier use appears in the later band.
            matches = [e for e in matches if e["id"] == 403 and e["level"] == "5"]
        check(len(matches) <= 1, f"Check classifier {token}")
        if matches:
            row = matches[0]
            measures[token] = dict(track="hsk", level=row["level"])
        else:
            measures[token] = dict(track="unlisted")
    return dict(edition=design["edition"], attribution=dictionary["hskAttribution"],
                cues=FOCUS, words=lexicon, measures=measures, nouns=sorted(NOUNS - terms.keys()),
                patterns=[frame(ref, parts) for ref, parts in rules.values()])


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path, help="Local HSK-3.0-main or New HSK (2025) directory")
    parser.add_argument("--check", action="store_true", help="Validate the committed resource without rewriting it")
    args = parser.parse_args()
    bundle = build(args.source)
    # One row per annotation keeps future wording changes reviewable.
    def compact(value):
        return json.dumps(value, ensure_ascii=False)
    rows = []
    for key, group in bundle.items():
        if isinstance(group, list):
            body = "[\n    " + ",\n    ".join(map(compact, group)) + "\n  ]"
        elif isinstance(group, dict):
            pairs = [compact(k) + ": " + compact(v) for k, v in group.items()]
            body = "{\n    " + ",\n    ".join(pairs) + "\n  }"
        else:
            body = compact(group)
        rows.append("  " + compact(key) + ": " + body)
    data = "{\n" + ",\n".join(rows) + "\n}"
    if args.check:
        check(read(OUTPUT) == bundle, f"Regenerate {OUTPUT}")
    else:
        OUTPUT.write_text(data + "\n", encoding="utf-8")
    print(f'{len(bundle["patterns"])} frames, {len(bundle["words"])} words and {len(bundle["measures"])} classifiers')


if __name__ == "__main__":
    main()
