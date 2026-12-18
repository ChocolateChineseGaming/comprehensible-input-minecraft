"""Read the supplied HSK list locally. Write design reports only, never game resources."""
import argparse
import base64
import csv
import hashlib
import json
import os
import re
import subprocess
import sys
import tempfile
from collections import Counter, defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
DESIGN = ROOT / "docs/learning"
GAME = ROOT / "src/main/resources/assets/comprehensible-input"
LEVELS = ("1", "2", "3", "4", "5", "6", "7-9")
LISTENING = DESIGN / "listening.json"
EXTENSION_LABELS = {"everyday": "日常扩展", "game": "游戏场景"}


def read(path):
    return json.loads(path.read_text(encoding="utf-8-sig"))


def check(ok, message):
    if not ok:
        raise ValueError(message)


def rank(level):
    """Ordinal for comparison only. The final source band is always labelled 7–9."""
    return LEVELS.index(str(level)) + 1


def listening_bands(source):
    bands = source["bands"]
    check([b["levels"] for b in bands] == [list(LEVELS[:3]), list(LEVELS[3:6]), list(LEVELS[6:])],
          "Expected beginner 1–3, intermediate 4–6 and advanced 7–9")
    for band in bands:
        check(band["rate"] > 0 and band["maxSyllables"] > 0
              and 0 <= band["settleMs"] < band["restMs"] < band["repeatMs"],
              f"Invalid pace for {band['id']}")
    check(bands[0]["rate"] < bands[1]["rate"] <= bands[2]["rate"]
          and bands[0]["maxSyllables"] < bands[1]["maxSyllables"] <= bands[2]["maxSyllables"],
          "Keep the beginner profile shorter and slower")
    return bands


def review_immersion(source, events):
    settings, timing = source["immersion"], source["timing"]
    check(set(settings["minimumMs"]) == {b["id"] for b in source["bands"]},
          "Assign a reading time to each learner band")
    values = [settings[k] for k in ("gapMs", "maxPerMinute", "repeatMs", "followRepeatMs", "afterSpeechMs",
                                    "fadeMs", "switchGuardMs", "holdCheckMs")]
    values.extend(settings["minimumMs"].values())
    for key in ("gapOptionsMs", "readingOptionsMs"):
        options = settings[key]
        check(options and options == sorted(set(options)), f"Review {key}")
        values.extend(options)
    check(all(type(n) is int and n > 0 for n in values)
          and settings["gapMs"] in settings["gapOptionsMs"], "Invalid immersion timing")
    topics = {photo: group for group, ids in settings["activities"].items() for photo in ids}
    check(Counter(p for ids in settings["activities"].values() for p in ids)
          == Counter(timing["ongoing"] + timing["result"]), "Group each automatic event exactly once")
    for start, finish in settings["waitForResult"].items():
        check(start in timing["ongoing"] and finish in timing["result"] and topics[start] == topics[finish]
              and events[start].get("subject") and events[start]["subject"] == events[finish].get("subject"),
              f"Review paired outcome {start} and {finish}")


def csv_file(path, headings, rows):
    with path.open("w", encoding="utf-8-sig", newline="") as out:
        writer = csv.writer(out)
        writer.writerow(headings)
        writer.writerows(rows)


def read_source(folder, design):
    if (folder / "New HSK (2025)").is_dir():
        folder = folder / "New HSK (2025)"
    standard = folder / "standard.json"
    check(standard.is_file() and read(standard)["standard"] == design["edition"],
          "Expected the New HSK (2025) directory with its standard.json")
    numbers, words, patterns, counts = {}, defaultdict(list), {}, {}
    classifiers = defaultdict(list)
    for level in LEVELS:
        files = folder / "HSK Words"
        filename = f"HSK_Level_{level}_words.txt"
        plain = (files / filename).read_text(encoding="utf-8-sig").splitlines()
        rich = (files / "temp" / filename).read_text(encoding="utf-8-sig").splitlines()
        grammar = read(folder / f"HSK Grammar/json/HSK {level}.json")
        check(len(plain) == len(rich), f"File lengths differ at HSK {level}")
        before = len(numbers)
        for head, row in zip(plain, rich):
            number, levels, text, pinyin, pos = row.split("\t")
            check(head == text and level in re.findall(r"7-9|[1-6]", levels), row)
            check(numbers.setdefault(number, row) == row, f"Inconsistent entry {number}")
            # Only strip sense indices. Never infer a compound from its characters.
            word = re.sub(r"[0-9]+$", "", head)
            words[word].append(dict(id=int(number), level=level, reading=pinyin, pos=pos))
        counts[level] = dict(rows=len(rich), new=len(numbers) - before, grammar=len(grammar))
        for index, row in enumerate(grammar, 1):
            ref = f"{level}.{index}"
            if row["类别名称"] == "量词" and row["细目"] == "名量词":
                items = row["语法内容"].split("：")[-1]
                for item in items.split("、"):
                    classifiers[re.sub(r"[0-9]+$", "", item)].append(ref)
            if ref in design["grammar"]:
                label, *anchors = design["grammar"][ref]
                check(all(part in " ".join(row.values()) for part in anchors),
                      f"Review grammar reference {ref} after source changes")
                patterns[ref] = dict(label=label, level=rank(level))
    check(set(patterns) == set(design["grammar"]), "Missing grammar references")
    check(set(map(int, numbers)) == set(range(1, 11001)), "Unexpected 2025 word ID range")
    for term, entry in design["extensions"].items():
        check(term not in words, f"Review extension {term}, now in the supplied lists")
        check(entry["category"] in EXTENSION_LABELS and entry["english"].strip(),
              f"Missing teaching category or gloss for {term}")
    return words, patterns, counts, classifiers


def entries_for(word, words, senses):
    entries = words.get({"没": "没（有）"}.get(word, word), [])
    if word in senses:
        number, level, role = senses[word]
        entries = [e for e in entries if e["id"] == number and e["level"] == str(level)
                   and role in e["pos"]]
        check(len(entries) == 1, f"Check sense for {word}")
    return entries


def describe(tokens, refs, words, patterns, senses):
    """Preserve unknowns and alternate readings. A maximum here is only over matched units."""
    units = []
    for word in tokens.split():
        entries = entries_for(word, words, senses)
        unit = dict(word=word)
        if len(entries) == 1:
            unit.update(id=entries[0]["id"], level=entries[0]["level"])
        elif entries:
            unit["candidates"] = [f'{e["level"]} #{e["id"]}' for e in entries]
        units.append(unit)
    word_max = max((u["level"] for u in units if "level" in u), key=LEVELS.index, default=None)
    grammar_max = max(patterns[r]["level"] for r in refs)
    return dict(units=units, wordMax=word_max, grammarMax=grammar_max)


def annotations(audit, refs, patterns, extensions):
    matched, missing, ambiguous = [], [], []
    for u in audit["units"]:
        word = u["word"]
        if "level" in u:
            matched.append(f'{word} {u["level"]} (#{u["id"]})')
        elif "candidates" in u:
            ambiguous.append(f'{word} [{", ".join(u["candidates"])}]')
        else:
            check(word in extensions, f"Unclassified extension {word}")
            missing.append(word)
    grammar = [f'{r} {patterns[r]["label"]}' for r in refs]
    categories = [EXTENSION_LABELS[extensions[t]["category"]] + " · " + t for t in missing]
    if ambiguous:
        categories.append("词义待核")
    return [" / ".join(categories) or "HSK 词汇",
            " / ".join(matched), audit["wordMax"], " / ".join(grammar), audit["grammarMax"],
            "、".join(missing), "、".join(ambiguous)]


COLUMNS = ["用词分类", "词、级别与词号", "已匹配词最高级", "所选语法与本地索引", "所选语法最高级",
           "未匹配独立词条", "多义或跨级待核"]


def review_fixed(words, patterns, design, library):
    with (DESIGN / "fixed.tsv").open(encoding="utf-8") as file:
        rows = list(csv.DictReader(file, delimiter="\t"))
    tagged = {r["id"]: r for r in rows}
    check(len(tagged) == len(rows), "Duplicate sentence annotations")
    report = []
    for group, items in library.items():
        for item in items:
            key, zh = item["id"], item["chinese"]
            check(key in tagged, f"Annotate new sentence {key}")
            row = tagged.pop(key)
            tokens, refs = row["tokens"], row["patterns"].split()
            check(tokens.replace(" ", "") + "。" == zh, f"Recheck sentence {key}")
            info = describe(tokens, refs, words, patterns, design["senses"])
            report.append([group, key, zh, tokens, *annotations(info, refs, patterns, design["extensions"])])
    check(not tagged, f"Stale annotations {list(tagged)}")
    return report


def review_scenes(design, words, patterns, library):
    report, photos = [], set()
    evidence = read(GAME / "language/evidence.json")
    for chapter in design["chapters"]:
        if "startAt" in chapter:
            check(chapter["startAt"] in {line["photo"] for line in chapter["lines"]},
                  f"Missing opening scene for {chapter['id']}")
        for event in chapter["lines"]:
            photo = event["photo"]
            check(photo not in photos, f"Duplicate event {photo}")
            photos.add(photo)
            hint = event["keyword"]
            check(hint["words"] in event["forms"][0]["words"].replace(" ", "") and
                  len(hint["words"]) == len(hint["pinyin"].split()) and hint["english"], photo)
            source_lines = {}
            if "item" in event:
                # Food comparisons share a pattern, never an evidence group.
                group = event["fact"].lower()
                rule = evidence[group]
                check(rule["trigger"] == "eat" and
                      event["item"] in {f"minecraft:{key}" for key in rule["targets"]},
                      f"Food evidence changed for {photo}")
                source_lines = {item["id"]: item for item in library[group]}
            for form in event["forms"]:
                tokens, refs = form["words"], form["grammar"]
                zh = tokens.replace(" ", "")
                check(len(form["pinyin"].split()) == len(zh) and form["english"].strip(), zh)
                check(all(k in zh for k in form["focus"].split("…")), zh)
                if source_lines:
                    original = source_lines[form["sourceId"]]
                    check(original["chinese"] == zh + "。" and
                          original["pinyin"] == form["pinyin"].split() and
                          original["english"] == form["english"].replace("’", "'"),
                          f"Review sample against original sentence {form['sourceId']}")
                info = describe(tokens, refs, words, patterns, design["senses"])
                for unit in info["units"]:
                    check(unit.get("level") in LEVELS or unit["word"] in design["extensions"],
                          f"Unreviewed term in {zh}: {unit}")
                form.update(info)
                report.append([chapter["zh"], event["name"], event["fact"], zh + "。",
                               form["pinyin"], form["english"],
                               *annotations(info, refs, patterns, design["extensions"])])
    return report


def review_extensions(extensions, fixed, samples):
    rows = []
    for word, entry in extensions.items():
        existing = [r[2] for r in fixed if word in r[-2].split("、")]
        previews = [r[3] for r in samples if word in r[-2].split("、")]
        check(existing or previews, f"Unused extension {word}")
        rows.append([word, EXTENSION_LABELS[entry["category"]], entry["english"],
                     len(existing), len(previews), (previews or existing)[0]])
    return rows


def review_objects(words):
    report = []
    for key, entry in read(GAME / "language/objects.json").items():
        name = entry["chinese"]
        # Record all candidates, including homographs, without assuming the in-game sense.
        matches = words.get(name, [])
        refs = " / ".join(f'{r["level"]} #{r["id"]} {r["reading"]}' for r in matches)
        report.append([key, name, entry["english"], entry["classifier"], refs])
    return report


def review_classifiers(words, classifiers, objects):
    """Keep grammar and word evidence separate, e.g. 碗 is also a borrowed classifier."""
    usage = Counter(row[3] for row in objects)
    report = []
    for unit, reading in read(GAME / "language/classifiers.json").items():
        refs = classifiers.get(unit, [])
        hits = {}
        for entry in words.get(unit, []):
            if "量" in entry["pos"] and reading == entry["reading"]:
                hits.setdefault(entry["id"], []).append(entry["level"])
        details = " / ".join(f'#{key} ({"、".join(levels)})' for key, levels in hits.items())
        report.append([unit, reading, usage[unit], " / ".join(refs), details])
    return report


def coverage(fixed):
    complete = [row for row in fixed if not any(row[-2:])]
    result = {}
    for level in LEVELS:
        passed = [row for row in complete if LEVELS.index(row[-5]) <= LEVELS.index(level)
                  and int(row[-3]) <= rank(level)]
        result[level] = {"lines": len(passed), "groups": len({r[0] for r in passed})}
    return result


def verify_food_timing(cache):
    """Optional check against the local Gradle cache. No downloads or game launch."""
    version = read(LISTENING)["minecraft"]
    game = cache / "fabric-loom" / version
    jars = [game / "minecraft-common.jar"]
    for lib in read(game / "mojang_minecraft_info.json")["libraries"]:
        artifact = lib["downloads"].get("artifact")
        if not artifact or lib["name"].count(":") != 2:
            continue
        folder = cache / "modules-2/files-2.1" / lib["name"].replace(":", "/")
        jars.append(folder / artifact["sha1"] / Path(artifact["path"]).name)
    for jar in jars:
        check(jar.is_file(), f"Missing cached dependency {jar.name}")
    java = ROOT / "tools/CheckFoodTiming.java"
    with tempfile.TemporaryDirectory() as work:
        subprocess.run(["java", "-Djava.awt.headless=true", "-cp",
                        os.pathsep.join(str(j.resolve()) for j in jars), str(java), str(LISTENING)],
                       cwd=work, stdout=sys.stderr, check=True, timeout=90)


def review_food_phrases(source, events, objects, design, words, patterns):
    """Only expand reviewed verb-object pairs that match a specific ongoing use."""
    evidence = read(GAME / "language/evidence.json")
    for photo, phrase in source["foodPhrases"].items():
        event = events[photo]
        fact, obj, tokens = phrase["fact"], phrase["object"], phrase["words"]
        rule = evidence[fact.lower()]
        check(all(type(phrase[k]) is int and phrase[k] > 0 for k in ("useMs", "ticks")),
              f"Review nominal use time for {photo}")
        check(photo in source["timing"]["ongoing"] and fact == event["fact"]
              and obj == event.get("subject", "item/" + event.get("item", ""))
              and obj in objects and obj in {f"item/minecraft:{k}" for k in rule["targets"]},
              f"Review food evidence for {photo}")
        # A bucket establishes milk, but does not tell us which animal it came from.
        check((rule["trigger"] == "eat" and tokens == "吃 " + objects[obj]["original"])
              or (rule["trigger"] == "drink" and obj == "item/minecraft:milk_bucket"
                  and tokens == "喝 奶"), f"Check action and object in {tokens}")
        # Both views must teach the same verb and object with the same reading.
        full = next((f for f in event["forms"] if f["words"] == "我 在 " + tokens), None)
        check(full and full["pinyin"].startswith("Wǒ zài ")
              and full["english"].startswith("I’m " + ("eating " if tokens.startswith("吃") else "drinking "))
              and full["english"].endswith("."), f"Missing matching full sentence for {photo}")
        phrase.update(pinyin=full["pinyin"].removeprefix("Wǒ zài "),
                      english=full["english"].removeprefix("I’m ").removesuffix("."),
                      grammar=["1.30"])
        phrase.update(describe(tokens, phrase["grammar"], words, patterns, design["senses"]))
        check(phrase["units"] == full["units"][2:] and len(phrase["units"]) == 2,
              f"Review phrase segmentation for {photo}")


def review_observation(line, event):
    """Match the player's action to this target. Possession alone cannot prove pickup."""
    seen = event.get("observed", {})
    subject = line["object"]
    rule = line["requires"]
    check(event.get("before") and len(line["beforeLabel"]) == 2 and all(line["beforeLabel"]),
          f"Missing starting view for {event['photo']}")
    check(line["fact"] == event["fact"] and subject == event["subject"]
          and rule == {"DOOR_OPEN": "open", "DOOR_CLOSE": "close", "OPEN": "open",
                       "PICKUP": "pickup"}.get(event["fact"]), f"Wrong observation for {subject}")
    if rule == "pickup":
        check(seen.get("pickedUpByPlayer") == subject and seen.get("inInventory") == subject
              and type(seen.get("count")) is int and seen["count"] > 0,
              f"Missing matching pickup or inventory evidence for {subject}")
    else:
        check(seen.get("playerInteracted") is True and seen.get("wasOpen") is (rule == "close")
              and seen.get("open") is (rule == "open"), f"Unconfirmed state change for {subject}")


# Only these action chunks may be taught ahead of the learner's target.
# Each frame also locks the actor, aspect and result. Only the noun slot varies.
ACTION_FRAMES = {
    "DOOR_OPEN":     ("打开",  "我 打开 了 {}", None),
    "DOOR_CLOSE":    ("关 上", "我 关 上 了 {}", "3.57"),
    "OPEN":          ("打开",  "我 打开 了 {}", None),
    "PICKUP":        ("捡 到", "我 捡 到 了 {}", "3.57"),
    "FINISH_EATING": ("吃 完", "我 吃 完 {} 了", "2.48"),
    "CHOPPING":      ("砍",    "我 在 砍 {}", None),
    "SHEAR_SHEEP":   ("剪 下", "我 剪 下 了 {}", "3.58"),
}


def noun_variant(form, old, name, terms):
    """Replace one reviewed noun, preserving every other character and syllable."""
    tokens = form["words"].split()
    check(tokens.count(old) == 1, f"Expected one {old} in {tokens}")
    index = tokens.index(old)
    start = sum(map(len, tokens[:index]))
    reading = form["pinyin"].split()
    check(reading[start:start + len(old)] == terms[old]["pinyin"], f"Check reading for {old}")
    tokens[index] = "白色 羊毛" if name == "白色羊毛" else name
    reading[start:start + len(old)] = terms[name]["pinyin"]

    # English articles change when moving between wood and a countable log.
    english = form["english"]
    before, after = terms[old]["english"], terms[name]["english"]
    if "chopping" in english:
        articles = {"wood": "wood", "log": "a log", "oak log": "an oak log"}
        before, after = articles[before], articles[after]
    elif "some wood" in english:
        before, after = "some wood", "the " + after
    check(english.count(before) == 1, f"Check noun phrase {before} in {english}")
    return dict(words=" ".join(tokens), pinyin=" ".join(reading), english=english.replace(before, after),
                grammar=form["grammar"], focus=form["focus"], noun=name)


def review_action(line, event, catalog, starts, plan, design, words, patterns, pickup, glossary):
    fact = event["fact"]
    entry = catalog["entries"][line["object"]]
    terms = catalog["terms"]
    action, frame, complement = ACTION_FRAMES[fact]
    check(entry.get("use") != "lookup", f"Cannot shorten a lookup-only name for {fact}")
    # The sheep is the target of the action. The Chinese object of 剪 is its wool.
    noun = "羊毛" if fact == "SHEAR_SHEEP" else entry["beginner"]
    check(line["action"] == action, f"Keep the action for {fact}")
    if fact == "PICKUP":
        chinese, pinyin, english = pickup
        check(chinese == "我捡到了{object}。" and pinyin == "Wǒ jiǎn dào le"
              and english == "I picked up {object}.", "Recheck the pickup template")
        check(terms[noun]["english"] in {"wood", "wool"}, f"Review pickup article for {noun}")
        line.update(words=frame.format(noun), pinyin=" ".join([pinyin, *terms[noun]["pinyin"]]),
                    english=english.replace("{object}", "some " + terms[noun]["english"]))
    elif "pinyin" not in line:
        full = next((f for f in event["forms"] if f["words"] == line["words"]), None)
        check(full, f"Missing equivalent scene sentence for {fact}")
        line.update({key: full[key] for key in ("pinyin", "english", "grammar")})
    check(line["words"] == frame.format(noun) and len(line["note"]) == 2 and all(line["note"]),
          f"Review action and noun for {fact}")
    check(not complement or complement in line["grammar"], f"Missing result complement for {fact}")
    if "visual" in line:
        check(line["visual"] == noun and noun in starts, f"Check early visual label {noun}")

    def annotate(form, name):
        zh = form["words"].replace(" ", "")
        check(zh and len(zh) == len(form["pinyin"].split()) and form["english"], f"Review {zh}")
        form.update(describe(form["words"], form["grammar"], words, patterns, design["senses"]))
        for unit in form["units"]:
            w = unit["word"]
            if "level" not in unit and w not in design["extensions"]:
                check(w == name and terms[w]["track"] in EXTENSION_LABELS and "candidates" not in unit,
                      f"Unreviewed term in {zh}: {unit}")
                unit["category"] = terms[w]["track"]
        form["noun"] = name
        glossary[name] = dict(english=terms[name]["english"], category=terms[name]["track"],
                              pinyin=" ".join(terms[name]["pinyin"]))
        if form.get("manualOnly"):
            return
        verbs = [rank(u["level"]) for u in form["units"] if u["word"] in action.split()]
        check(len(verbs) == len(action.split()), f"Check action segmentation in {zh}")
        form["actionLevel"] = max(verbs + ([patterns[complement]["level"]] if complement else []))
        form["baseGrammarMax"] = max(patterns[r]["level"] for r in form["grammar"] if r != complement)
        form["focus"] = action.replace(" ", "")
        form["introduceAt"] = starts.get(name, 1)
        form["prior"] = {w: rank(terms[w]["level"]) if "level" in terms[w] else None
                         for w in plan["requires"].get(name, [])}

    annotate(line, noun)
    if "intermediate" in line:
        target = line["intermediate"]
        check(target.split().count(noun) == 1 and (fact != "PICKUP" or target == f"我 把 {noun} 捡 起来 了")
              and target in {f["words"] for f in event["forms"]},
              f"Review intermediate action practice in {target}")
    if fact == "SHEAR_SHEEP" or noun == entry["original"]:
        return
    # Keep words used to distinguish block types available for lookup without
    # turning them into the next automatic lesson when a learner knows 木头.
    recognition = entry.get("recognition")
    forms = [("specific", entry["intermediate"]), ("recognition", recognition),
             ("exact", entry["original"])]
    for key, name in forms:
        if not name or name == noun:
            continue
        if key == "specific":
            check(name in starts and starts[name] >= 4, f"Review introduction of {name}")
        if key == "recognition":
            check(starts.get(name) == 7, f"Reserve {name} for explicit lookup through HSK 6")
        variant = noun_variant(line, noun, name, terms)
        variant.update({field: line[field] for field in ("fact", "object", "action", "note")})
        if "requires" in line:
            variant["requires"] = line["requires"]
        if key == "exact":
            variant["manualOnly"] = True
        if key == "recognition":
            variant["recognitionOnly"] = True
        annotate(variant, name)
        line[key] = variant

    # A learner may deliberately select another syntax or verb (e.g. 捡起).
    # In that case the name buttons must preserve that exact choice too.
    names = list(dict.fromkeys([noun, *(name for _, name in forms if name)]))
    line["comparisons"] = {}
    for full in event["forms"]:
        if full["words"] == line["words"]:
            continue
        found = [n for n in names if n in full["words"].split()]
        check(len(found) == 1, f"Identify a single noun in {full['words']}")
        old = found[0]
        group = []
        for name in names:
            variant = noun_variant(full, old, name, terms)
            variant.update(sourceWords=full["words"], manualOnly=True)
            annotate(variant, name)
            group.append(variant)
        line["comparisons"][full["words"]] = group


def name_comparisons(listening):
    """Audit the noun slot in each sentence without counting variants as new events."""
    for collection in ("observations", "shortForms"):
        for line in listening[collection].values():
            if "exact" not in line:
                continue
            versions = {line[key]["noun"]: line[key] for key in ("specific", "recognition", "exact") if key in line}
            groups = {line["words"]: [line, *versions.values()], **line["comparisons"]}
            for original, group in groups.items():
                frame = None
                for form in group:
                    name = form["noun"]
                    zh = form["words"].replace(" ", "")
                    check(zh.count(name) == 1, f"Ambiguous noun in {zh}")
                    masked = zh.replace(name, "□")
                    frame = frame or masked
                    check(masked == frame, f"Action changed in {zh}")
                    yield [line["object"], line["fact"], original.replace(" ", "") + "。", frame + "。",
                           name, zh + "。", form["pinyin"], form["english"], " / ".join(form["grammar"])]


def before_targets(source, events, catalog, plan):
    """Reuse the picture dictionary and identify just one object per starting view."""
    examples = {(ex["frame"], ex["id"]): ex["box"] for scene in plan["scenes"] for ex in scene["examples"]}
    extra = source["beforeTargets"]
    targets = {}
    for photo, line in source["observations"].items():
        frame, key = events[photo]["before"], line["object"]
        if (frame, key) in examples:
            box, digest = examples[frame, key], plan["frames"][frame]
        else:
            check(frame in extra and extra[frame]["object"] == key, f"Missing target in {frame}")
            box, digest = extra[frame]["box"], extra[frame]["sha256"]
        x, y, width, height = box
        check(0 <= x < x + width <= 100 and 0 <= y < y + height <= 100
              and re.fullmatch(r"[a-f0-9]{64}", digest), f"Invalid target for {frame}")
        noun = catalog["entries"][key]["beginner"]
        term = catalog["terms"][noun]
        targets[frame] = dict(object=key, box=box, sha256=digest, words=noun, english=term["english"],
                              pinyin=" ".join(term["pinyin"]), level=term.get("level"), track=term["track"])
    return targets


def review_result_cues(source):
    """Only these first-person outcomes can omit 我 in the optional short mode."""
    check(type(source["resultCueMs"]) is int and source["resultCueMs"] > 0, "Invalid result cue duration")
    for photo, cue in source["resultCues"].items():
        full = source["observations"].get(photo) or source["shortForms"].get(photo)
        check(full and photo in source["timing"]["result"] and full["words"] == "我 " + cue["words"]
              and full["pinyin"].startswith("Wǒ ") and full["units"][0]["word"] == "我"
              and cue["english"].strip(), f"Review first-person result for {photo}")
        reading = full["pinyin"].removeprefix("Wǒ ")
        cue.update(pinyin=reading[0].upper() + reading[1:], units=full["units"][1:])
        for key in ("object", "fact", "noun", "action", "focus", "note", "grammar", "grammarMax",
                    "actionLevel", "baseGrammarMax", "prior", "introduceAt", "visual", "requires"):
            if key in full:
                cue[key] = full[key]
        check(len(cue["pinyin"].split()) == len(cue["words"].replace(" ", ""))
              and " ".join(u["word"] for u in cue["units"]) == cue["words"],
              f"Review result reading and word boundaries for {photo}")


def practice_examples(source, events):
    """Resolve each slot to an existing reviewed line belonging to its own scene."""
    seen = set()
    for group in source["practiceGroups"]:
        slots, change = group["slots"], group["change"]
        check(change in ("action", "object") and group["patterns"] and
              len(slots) == len(set(slots.values())) >= 2, f"Review practice group {group}")
        common = set()
        for photo, slot in slots.items():
            event = events[photo]
            observed = source["observations"].get(photo)
            if observed:
                verb, noun = observed["action"], observed["noun"]
            elif photo in source["foodPhrases"]:
                verb, noun = source["foodPhrases"][photo]["words"].split()
            else:
                check(event["fact"] == "HOLD" and event["kind"] == "manual", f"Review exercise for {photo}")
                verb, noun = "拿 着", event["keyword"]["words"]
            if change == "action":
                check(observed and slot == verb, f"No confirmed action for {photo}")
                common.add((noun, observed["object"]))
            else:
                check(slot == noun, f"Different target for {photo}")
                common.add(verb)
        check(len(common) == 1, f"Only one part can vary in {group}")
        for pattern in group["patterns"]:
            check(pattern.split().count("□") == 1, f"Review practice slot in {pattern}")
            for photo, slot in slots.items():
                event = events[photo]
                forms = [*event["forms"], source["observations"].get(photo, {})]
                sentence = pattern.replace("□", slot)
                form = next((f for f in forms if f.get("words") == sentence), None)
                key = (photo, change, sentence)
                check(form and key not in seen, f"Expected a unique reviewed practice example for {key}")
                seen.add(key)
                yield ["换动作" if change == "action" else "换物品", pattern.replace(" ", ""),
                       slot.replace(" ", ""), photo, event["fact"], sentence.replace(" ", "") + "。",
                       form["pinyin"], form["english"]]


def review_listening(source, design, words, patterns):
    """Keep lower-detail teaching lines outside each event's equivalent paraphrases."""
    check(source["edition"] == design["edition"], "Listening plan uses another HSK edition")
    listening_bands(source)
    events = {e["photo"]: e for c in design["chapters"] for e in c["lines"]}
    timing = source["timing"]
    check(set(timing) == {"ongoing", "result", "manual"}
          and Counter(k for ids in timing.values() for k in ids) == Counter(events.keys()),
          "Assign exactly one timing rule to each scene")
    check(set(timing["manual"]) == {k for k, e in events.items() if e["kind"] == "manual"},
          "Holding a tool or item is a manual exercise")
    review_immersion(source, events)
    catalog = read(DESIGN / "object-levels.json")
    check(source["minecraft"] == catalog["minecraft"]
          and f'minecraft_version={source["minecraft"]}' in (ROOT / "gradle.properties").read_text().splitlines(),
          "Review food timing after changing Minecraft versions")
    objects = catalog["entries"]
    plan = read(DESIGN / "object-plan.json")
    check(all(plan[key] == catalog[key] == source[key] for key in ("minecraft", "edition")),
          "Review noun introductions after changing Minecraft or HSK versions")
    starts = {word: rank(level) for level, group in plan["introduce"].items() for word in group}
    review_food_phrases(source, events, objects, design, words, patterns)
    check({key for key, e in events.items() if "observed" in e} == set(source["observations"]),
          "Pair each observed outcome with its own exercise")
    for photo, line in source["observations"].items():
        check(photo in timing["result"], "Observations require a result")
        review_observation(line, events[photo])
    source["beforeTargets"] = before_targets(source, events, catalog, plan)
    source["visualTerms"] = {}
    pickup = read(GAME / "language/templates.json")["pickup"][0]
    for photo, short in (*source["shortForms"].items(), *source["observations"].items()):
        event = events[photo]
        check(event["fact"] == short["fact"] and event["subject"] == short["object"]
              and short["object"] in objects and photo not in timing["manual"],
              f"Review evidence for {photo}")
        review_action(short, event, catalog, starts, plan, design, words, patterns,
                      pickup, source["visualTerms"])
    review_result_cues(source)
    check(len({t["id"] for t in source["traces"]}) == len(source["traces"]), "Duplicate trace")
    for trace in source["traces"]:
        last, current = -1, None
        check(trace["steps"] and trace["steps"][0][0] == 0, "Start a trace at zero")
        if trace.get("limitToUse"):
            check(Counter(step[1] for step in trace["steps"]) == Counter(source["foodPhrases"].keys()),
                  "Review each food once in the default-duration comparison")
        for ms, photo, *phase in trace["steps"]:
            check(isinstance(ms, int) and ms > last and photo in events and phase in ([], ["cancel"], ["before"]),
                  f"Invalid cue in {trace['id']}")
            if phase == ["before"]:
                check(photo in source["observations"], "No verified starting view")
            elif phase:
                check(photo == current and "cancel" in events[photo], "No active action to cancel")
            elif events[photo]["fact"] == "FINISH_EATING":
                check(current == "bite", "Completion requires an uninterrupted matching action")
            last, current = ms, None if phase else photo
        if "sampleSpeechMs" in trace:
            sentences = {source["observations"][photo]["words"].replace(" ", "")
                         for _, photo, *phase in trace["steps"] if not phase and photo in source["observations"]}
            for sentence, duration in trace["sampleSpeechMs"].items():
                check(sentence in sentences and type(duration) is int and duration > 0 and duration % 50 == 0,
                      f"Invalid measured speech timing in {trace['id']}")
    return source


def pacing_audit(fixed, library, bands):
    """Audit the language and estimated timing of existing lines without authorizing playback."""
    sentences = {s["id"]: s for group in library.values() for s in group}
    out = []
    for row in fixed:
        group, key, zh = row[:3]
        n = len(sentences[key]["pinyin"])
        check(n == len(zh.rstrip("。")), f"Misaligned syllables in {key}")
        values = [group, key, zh, n]
        for band in bands:
            limit = rank(band["levels"][-1])
            issues = []
            if group == "drink_milk":
                issues.append("奶的来源未知")
            if row[-1]:
                issues.append("词义待核")
            if row[-5] and rank(row[-5]) > limit:
                issues.append("词汇超出本档")
            if int(row[-3]) > limit:
                issues.append("句式超出本档")
            if row[-2] and len(set(row[-2].split("、"))) > 1:
                issues.append("多个表外词")
            if n > band["maxSyllables"]:
                issues.append("句子较长")
            values.extend((round(n / band["rate"], 2), "、".join(issues) or "符合语言和长度条件"))
        out.append(values)
    return out


def preview(bundle, pictures, dest):
    """Include only referenced, local PNGs so a reviewer can open the file offline."""
    assets = {}
    for chapter in bundle["chapters"]:
        for event in chapter["lines"]:
            for key in ("photo", "before", "cancel"):
                name = event.get(key)
                if not name or name in assets:
                    continue
                check(re.fullmatch(r"[a-z-]+", name), f"Invalid frame name {name}")
                image = (pictures / f"{name}.png").read_bytes()
                check(image.startswith(b"\x89PNG\r\n\x1a\n"), f"Expected PNG for {name}")
                target = bundle["listening"]["beforeTargets"].get(name)
                if target:
                    check(hashlib.sha256(image).hexdigest() == target["sha256"],
                          f"Review the highlighted object on the changed frame {name}")
                assets[name] = "data:image/png;base64," + base64.b64encode(image).decode()
    html = (ROOT / "tools/learning_preview.html").read_text(encoding="utf-8")
    for key, file in (("POLICY", "listening.js"), ("PLAYER", "listening_player.js")):
        marker = "/*" + key + "*/"
        check(html.count(marker) == 1, f"Missing slot {key}")
        html = html.replace(marker, (ROOT / "tools" / file).read_text(encoding="utf-8"))
    for key, value in (("SCENES", bundle), ("FRAMES", assets)):
        placeholder = "/*" + key + "*/"
        check(html.count(placeholder) == 1, f"Missing slot {key}")
        data = json.dumps(value, ensure_ascii=False, separators=(",", ":"))
        html = html.replace(placeholder, data.replace("<", r"\u003c"))
    (dest / "index.html").write_text(html, encoding="utf-8")


def build(source, dest, pictures=None):
    design = read(DESIGN / "scenes.json")
    words, patterns, counts, classifiers = read_source(source, design)
    library = read(GAME / "sentences.json")
    fixed = review_fixed(words, patterns, design, library)
    samples = review_scenes(design, words, patterns, library)
    listening = review_listening(read(LISTENING), design, words, patterns)
    comparisons = list(name_comparisons(listening))
    examples = list(practice_examples(listening, {e["photo"]: e for c in design["chapters"] for e in c["lines"]}))
    pacing = pacing_audit(fixed, library, listening["bands"])
    extensions = review_extensions(design["extensions"], fixed, samples)
    objects = review_objects(words)
    units = review_classifiers(words, classifiers, objects)
    summary = dict(edition=design["edition"], levels=counts,
                   fixed=len(fixed), groups=len({r[0] for r in fixed}),
                   fixedWithMissing=sum(bool(r[-2]) for r in fixed),
                   fixedWithAmbiguity=sum(bool(r[-1]) for r in fixed),
                   fixedMatched=sum(not any(r[-2:]) for r in fixed), fixedCoverage=coverage(fixed),
                   fixedExtensionCategories=Counter(row[1] for row in extensions if row[3]),
                   extensionCategories=Counter(row[1] for row in extensions),
                   missingTerms=Counter(t for r in fixed for t in dict.fromkeys(r[-2].split("、")) if t).most_common(),
                   objectIds=len(objects), objectIdHits=sum(bool(r[-1]) for r in objects),
                   uniqueNames=len({r[1] for r in objects}),
                   uniqueNameHits=len({r[1] for r in objects if r[-1]}),
                   classifiers=len(units), classifierGrammarHits=sum(bool(r[3]) for r in units),
                   classifierEitherHits=sum(bool(r[3] or r[4]) for r in units),
                   sampleEvents=sum(len(ch["lines"]) for ch in design["chapters"]),
                   sampleSentences=len(samples), sampleWithExtensions=sum(bool(r[-2]) for r in samples),
                   shortForms=len(listening["shortForms"]), foodPhrases=len(listening["foodPhrases"]),
                   resultCues=len(listening["resultCues"]),
                   observations=len(listening["observations"]), timingScenarios=len(listening["traces"]),
                   nounComparisons=len(comparisons), practiceExamples=len(examples))
    check(dest.resolve().is_relative_to((ROOT / "out").resolve()),
          "Write HSK reports under this project's out directory")
    dest.mkdir(exist_ok=True, parents=True)
    csv_file(dest / "fixed.csv", ["组", "句子 ID", "原句", "人工分词", *COLUMNS], fixed)
    headings = ["组", "句子 ID", "原句", "音节数"]
    for band in listening["bands"]:
        headings.extend([band["zh"] + "估算秒数", band["zh"] + "上限初筛"])
    csv_file(dest / "listening.csv", headings, pacing)
    csv_file(dest / "practice.csv",
             ["练习", "固定部分", "对照内容", "画面", "事件", "例句", "拼音", "英文"], examples)
    csv_file(dest / "result-cues.csv",
             ["画面", "确认事件", "物品或方块编号", "动作短句", "拼音", "英文", "保留主语的短句"],
             ([photo, cue["fact"], cue["object"], cue["words"].replace(" ", "") + "。",
               cue["pinyin"], cue["english"], "我" + cue["words"].replace(" ", "") + "。"]
              for photo, cue in listening["resultCues"].items()))
    csv_file(dest / "action-names.csv",
             ["物品或方块编号", "确认事件", "对照原句", "固定部分", "称呼", "对照句", "拼音", "英文",
              "保留的语法索引"], comparisons)
    csv_file(dest / "observations.csv",
             ["动作前", "物品或方块编号", "确认事件", "短句", "拼音", "英文", "事实范围",
              "动作", "动作涉及的最高等级", "初级名称", "中级候选", "中级句式练习", "完整名称回看", *COLUMNS],
             ([p["beforeLabel"][0], p["object"], p["fact"], p["words"].replace(" ", "") + "。",
               p["pinyin"], p["english"], p["note"][0], p["action"].replace(" ", ""),
               LEVELS[p["actionLevel"] - 1], p["noun"], p.get("specific", p)["noun"],
               p["intermediate"].replace(" ", "") + "。" if "intermediate" in p else "",
               p.get("exact", p)["words"].replace(" ", "") + "。",
               *annotations(p, p["grammar"], patterns, design["extensions"])]
              for p in listening["observations"].values()))
    csv_file(dest / "food-phrases.csv",
             ["动作", "物品编号", "动宾短语", "拼音", "英文", "对应整句",
              "默认使用时长（毫秒）", "默认游戏刻数", *COLUMNS],
             ([p["fact"], p["object"], p["words"].replace(" ", ""), p["pinyin"], p["english"],
               "我在" + p["words"].replace(" ", "") + "。", p["useMs"], p["ticks"],
               *annotations(p, p["grammar"], patterns, design["extensions"])]
              for p in listening["foodPhrases"].values()))
    csv_file(dest / "samples.csv", ["场景", "动作", "证据类型", "例句", "拼音", "英文", *COLUMNS], samples)
    csv_file(dest / "extensions.csv", ["词语", "教学分类", "此处英文义", "固定旁白数", "样句数", "例句"],
             extensions)
    csv_file(dest / "objects.csv", ["游戏 ID", "中文名", "英文名", "项目量词", "同形词候选（未判词义）"], objects)
    csv_file(dest / "classifiers.csv", ["量词", "读音", "使用该量词的游戏 ID 数", "名量词语法索引",
                                         "对应词号（该词号出现的级别，含其他词性）"], units)
    (dest / "summary.json").write_text(json.dumps(summary, ensure_ascii=False, indent=2) + "\n",
                                       encoding="utf-8")
    bundle = dict(edition=design["edition"], chapters=design["chapters"], listening=listening,
                  extensions=design["extensions"], grammar=patterns)
    (dest / "samples.json").write_text(json.dumps(bundle, ensure_ascii=False, indent=2) + "\n",
                                       encoding="utf-8")
    if pictures:
        preview(bundle, pictures, dest)
    return summary


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path, help="HSK-3.0-main or its New HSK (2025) directory")
    parser.add_argument("--out", type=Path, default=ROOT / "out/hsk-review")
    parser.add_argument("--pictures", type=Path, help="Local scene PNGs for an optional silent preview")
    parser.add_argument("--verify-food", type=Path, metavar="GRADLE_CACHES",
                        help="Optionally verify food use times with Java and cached vanilla components")
    args = parser.parse_args()
    if args.verify_food:
        verify_food_timing(args.verify_food)
    print(json.dumps(build(args.source, args.out, args.pictures), ensure_ascii=False, indent=2))
