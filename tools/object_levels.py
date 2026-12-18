"""Export two sets of teaching names and graded suggestions without altering game resources."""
import argparse
import base64
import csv
import hashlib
import json
import re
import zipfile
from collections import Counter, defaultdict
from pathlib import Path

if __package__:
    from . import hsk_review as hsk
else:
    import hsk_review as hsk

SOURCE = hsk.DESIGN / "object-levels.json"
PLAN = hsk.DESIGN / "object-plan.json"
OBJECTS = hsk.GAME / "language/objects.json"
DEST = hsk.ROOT / "out/hsk-review"
KINDS = {"item": "物品", "block": "方块", "entity": "实体"}
TIERS = {"beginner": "初级", "intermediate": "中级"}
LEVELS = (*TIERS, "original")
PRECISE = {"lookup", "comparison", "inventory", "recipe", "count", "anki"}
SYLLABLE = re.compile(r"[a-züāáǎàēéěèīíǐìōóǒòūúǔùǖǘǚǜ]+")
STAGES = range(1, len(hsk.LEVELS) + 1)
MODES = {"within": "级内", "new": "看图引入", "known": "已认识",
         "wait": "暂不引入", "lookup": "仅查询", "conditional": "须确认名称"}
check = hsk.check


def unique_object(pairs):
    result = {}
    for key, value in pairs:
        check(key not in result, f"Duplicate JSON key {key}")
        result[key] = value
    return result


def read(path):
    return json.loads(path.read_text(encoding="utf-8-sig"), object_pairs_hook=unique_object)


def kind(key):
    return key.split("/", 1)[0]


def precise(key, row):
    tail = f"（{row['detail']}）" if "detail" in row else ""
    return f"{KINDS[kind(key)]} · {row['original']}{tail}"


def detail_parts(row):
    return re.findall(r"[一-鿿]+", row.get("detail", ""))


def resolve_name(catalog, key, tier, *, purpose="lookup", candidates=(), form=None):
    """Return a type label, never a guess about a specific stack, count, or event.

    Only an explicitly verified, single target allows a contextual name.
    A lookup-only record must not produce an automatic prompt.
    """
    check(tier in TIERS or tier == "advanced", f"Unknown tier {tier}")
    check(purpose in PRECISE or purpose == "focus", f"Unknown purpose {purpose}")
    row = catalog["entries"][key]
    if form is not None:
        row = catalog["forms"][form]
        check(row["parent"] == key, f"{form} is not a form of {key}")
    if purpose == "focus":
        visible = tuple(candidates)
        if row.get("use") == "lookup" or visible.count(key) != 1:
            return None
        if visible == (key,):
            return study_names(row, 7)[-1] if tier == "advanced" else row[tier]
    return precise(key, row)


def study_names(row, level):
    """Keep recognition vocabulary out of beginner and intermediate suggestions."""
    names = [row["beginner"]]
    if level >= 4:
        names.append(row["intermediate"])
    if level >= 7:
        optional = row.get("recognition")
        if optional:
            names.append(optional)
        # Some growing crops have the same game label as the harvested item.
        # The exact reference includes the qualifier, a standalone word does not.
        if row.get("detail") != "植株":
            names.append(row["original"])
    return names


def study_plan(catalog, design):
    """Validate opt-in teaching choices. Missing nominations never authorize a new word."""
    check(design["schema"] == 1 and design["minecraft"] == catalog["minecraft"]
          and design["edition"] == catalog["edition"], "Review study plan edition")
    check(set(design["introduce"]) == set(hsk.LEVELS), "Expected all HSK study bands")
    rows = catalog["entries"]
    vocabulary = defaultdict(list)
    for row in rows.values():
        if row.get("use") != "lookup":
            for name in set(study_names(row, 7)):
                vocabulary[name].append(row)
    starts = {}
    for level, words in design["introduce"].items():
        check(isinstance(words, list), f"Invalid list for HSK {level}")
        for word in words:
            check(word not in starts and word in vocabulary, f"Duplicated or unavailable focus {word}")
            starts[word] = hsk.rank(level)
    requires = design["requires"]
    for word, prior in requires.items():
        check(word in starts and isinstance(prior, list) and prior
              and set(prior) <= vocabulary.keys() and len(set(prior)) == len(prior),
              f"Review prerequisites for {word}")
    # A cycle would leave all members of the group waiting for each other.
    pending = set(requires)
    while pending:
        ready = {word for word in pending if not pending.intersection(requires[word])}
        check(ready, f"Cyclic word requirements {sorted(pending)[:5]}")
        pending -= ready
    plan = dict(starts=starts, requires=requires, contrasts=design["contrasts"],
                scenes=design["scenes"], frames=design["frames"])
    # A shorter label can accidentally be skipped if both versions unlock together.
    # Check that every proposed word can really be introduced at the proposed level.
    for word, level in starts.items():
        known = set(requires.get(word, ()))
        for earlier in known:
            check((earlier in starts and starts[earlier] <= level) or
                  catalog["terms"][earlier].get("level") in hsk.LEVELS[:level],
                  f"{earlier} is not available before {word}")
        check(any(recommend(catalog, plan, row, level, known=known) == ("new", word)
                  for row in vocabulary[word]), f"Unreachable suggestion {word} at HSK {level}")
    for case in design["contrasts"]:
        keys = case["ids"]
        check(len(set(keys)) == len(keys) >= 2 and set(keys) <= rows.keys()
              and case["zh"].strip() and case["en"].strip(), f"Review contrast {keys}")
    frames, targets = set(), set()
    for scene in design["scenes"]:
        check(scene["zh"] and scene["en"] and scene["examples"], "Incomplete picture set")
        for example in scene["examples"]:
            key, frame = example["id"], example["frame"]
            check(key in rows and key not in targets and rows[key].get("use") != "lookup", key)
            check(re.fullmatch(r"[a-z-]+", frame), f"Invalid frame name {frame}")
            x, y, width, height = example["box"]
            check(0 <= x < x + width <= 100 and 0 <= y < y + height <= 100, f"Invalid target {key}")
            frames.add(frame)
            targets.add(key)
    check(frames == set(design["frames"]), "Missing or unused scene image")
    return plan


def recommend(catalog, plan, row, level, *, known=(), allow_new=True):
    """Suggest one label for an isolated, verified target. No implied game action."""
    if isinstance(level, str) and level in hsk.LEVELS:
        level = hsk.rank(level)
    check(level in STAGES, f"Unknown learning level {level}")
    if "parent" in row:
        return "conditional", None
    if row.get("use") == "lookup":
        return "lookup", None

    def within(word):
        return catalog["terms"][word].get("level") in hsk.LEVELS[:level]

    for word in reversed(study_names(row, level)):
        if word in known:
            return "known", word
        if within(word):
            return "within", word
        if allow_new and word in plan["starts"] and level >= plan["starts"][word]:
            if all(w in known or within(w) for w in plan["requires"].get(word, ())):
                return "new", word
    return "wait", None


def picture_data(plan, folder):
    """Only embed the frames for which the marked subjects were reviewed."""
    frames = {}
    if folder:
        for name, digest in plan["frames"].items():
            contents = (folder / (name + ".png")).read_bytes()
            check(hashlib.sha256(contents).hexdigest() == digest,
                  f"Review target locations before using a different image for {name}")
            frames[name] = "data:image/png;base64," + base64.b64encode(contents).decode("ascii")
    return frames


def verify_terms(terms, design, words):
    for name, term in terms.items():
        check(re.fullmatch(r"[一-鿿NT]+", name) and name not in ("东西", "某物", "材料"),
              f"Invalid or overbroad term {name}")
        sounds = term["pinyin"]
        check(isinstance(sounds, list) and len(name) == len(sounds), f"Alignment {name}")
        for char, sound in zip(name, sounds):
            check(sound == char if char.isascii() else SYLLABLE.fullmatch(sound),
                  f"Invalid pinyin {name} {sound}")
        check(term["english"].strip() == term["english"] and term["english"], f"Gloss {name}")
        track = term["track"]
        fields = {"pinyin", "english", "track"}
        if track == "hsk":
            fields.update(("level", "wordId"))
            check(term["level"] in hsk.LEVELS and 1 <= term["wordId"] <= 11000, f"HSK {name}")
        else:
            check(track in hsk.EXTENSION_LABELS, f"Unknown track {name}")
        check(set(term) == fields, f"Unexpected fields {name}")
        if name in design["extensions"]:
            check(track == design["extensions"][name]["category"], f"Scene mismatch {name}")
        if words is None:
            continue
        hits = words.get(name, [])
        check(bool(hits) == (track == "hsk"), f"Review exact match {name}")
        if hits:
            matching = [e for e in hits if e["id"] == term["wordId"] and e["level"] == term["level"]
                        and "名" in e["pos"] and e["reading"] == "".join(sounds)]
            check(len(matching) == 1, f"Review noun sense and reading for {name}")


def verify_assets(catalog, objects, registry, loom):
    """Verify local 26.4 names without downloading or launching the client."""
    check(registry is not None, "Use --registry with --loom")
    version = catalog["minecraft"]
    indexes = (loom / "assets/indexes").glob(f"{version}-*.json")
    index = max(indexes, key=lambda f: f.stat().st_mtime, default=None)
    check(index is not None, f"No local language index for {version}")
    digest = read(index)["objects"]["minecraft/lang/zh_cn.json"]["hash"]
    zh = read(loom / "assets/objects" / digest[:2] / digest)
    with zipfile.ZipFile(loom / version / "minecraft-client.jar") as jar:
        en = json.loads(jar.read("assets/minecraft/lang/en_us.json"))

    def compare(tr, chinese, english):
        check((zh.get(tr), en.get(tr)) == (chinese, english), f"Review translation {tr}")

    for key, source in objects.items():
        compare(registry[key]["translation"], source["chinese"], source["english"])
        row = catalog["entries"][key]
        name = key.split(":")[1]
        if row["rule"] == "music":
            extra = "jukebox_song.minecraft." + name.removeprefix("music_disc_")
        elif row["rule"] == "template":
            extra = f"item.minecraft.{name}.new"
        elif row["rule"] == "pattern" and f"item.minecraft.{name}.desc" in zh:
            extra = f"item.minecraft.{name}.desc"
        else:
            continue
        compare(extra, row["detail"], row["detailEnglish"])
    for tr, form in catalog["forms"].items():
        compare(tr, form["original"], form["english"])
    for family in ("potion", "splash_potion", "lingering_potion"):
        prefix = f"item.minecraft.{family}.effect."
        check({k for k in zh if k.startswith(prefix)} <= catalog["forms"].keys(),
              f"Review new {family} forms")


def validate(catalog, objects, *, registry=None, hsk_dir=None, loom=None):
    rows, terms, rules = (catalog[key] for key in ("entries", "terms", "rules"))
    version = (hsk.ROOT / "gradle.properties").read_text(encoding="utf-8").splitlines()
    design = read(hsk.DESIGN / "scenes.json")
    check(catalog["schema"] == 1 and f"minecraft_version={catalog['minecraft']}" in version,
          "Review the dictionary for this game version")
    check(catalog["edition"] == design["edition"], "Different HSK editions")
    check(set(rows) == set(objects), f"Unreviewed or obsolete IDs {sorted(rows.keys() ^ objects.keys())[:8]}")
    if registry is not None:
        check(set(rows) == set(registry), "Registry IDs differ from the teaching dictionary")
    all_names = [*rows.values(), *catalog["forms"].values()]
    optional = {r["recognition"] for r in rows.values() if "recognition" in r}
    check(set(terms) == optional | {row[tier] for row in all_names for tier in LEVELS},
          "Missing or unused terms")
    check(set(rules) == {row["rule"] for row in rows.values()}, "Missing or unused rules")
    for group, rule in rules.items():
        check(all(rule[f].strip() for f in ("title", "note", "titleEnglish", "noteEnglish")),
              f"Missing guidance {group}")
    readings = catalog["detailReadings"]
    check(set(readings) == {s for row in rows.values() for s in detail_parts(row)},
          "Missing or unused qualifier readings")
    for label, sounds in readings.items():
        check(len(label) == len(sounds) and all(SYLLABLE.fullmatch(s) for s in sounds),
              f"Qualifier alignment {label}")
    units = read(OBJECTS.parent / "classifiers.json")
    check(all(not o["classifier"] or o["classifier"] in units for o in objects.values()),
          "Missing classifier reading")
    verify_terms(terms, design, hsk.read_source(hsk_dir, design)[0] if hsk_dir else None)
    references = {}
    fields = {*LEVELS, "rule", "detail", "detailEnglish", "use", "recognition"}
    for key, row in rows.items():
        check(re.fullmatch(r"(item|block|entity)/minecraft:[a-z0-9_]+", key), key)
        check(row["original"] == objects[key]["chinese"], f"Game name changed {key}")
        check(set(row) <= fields and row.get("use", "focus") in ("focus", "lookup"), key)
        if "recognition" in row:
            check(row["recognition"] not in {row[tier] for tier in LEVELS},
                  f"Duplicate recognition label for {key}")
        check(("detail" in row) == ("detailEnglish" in row), f"Missing qualifier {key}")
        if "detail" in row:
            check(row["detail"].strip() and row["detailEnglish"].strip(), f"Empty qualifier {key}")
        name = precise(key, row)
        check(name not in references, f"Ambiguous {name} for {references.get(name)} and {key}")
        references[name] = key
    for tr, row in catalog["forms"].items():
        parent = row["parent"]
        check(parent in rows and kind(parent) == "item", f"Missing form parent {tr}")
        prefix = "item.minecraft." + parent.split(":")[1] + ".effect."
        check((tr == "item.minecraft.lodestone_compass" and parent == "item/minecraft:compass")
              or (rows[parent]["rule"] == "potion" and tr.startswith(prefix)),
              f"Wrong translation family for {tr}")
        ref = precise(parent, row)
        check(ref not in references, f"Repeated reference {ref}")
        references[ref] = tr
    if loom:
        verify_assets(catalog, objects, registry, loom)


def groups(rows, tier):
    result = defaultdict(list)
    for key, row in rows.items():
        result[kind(key), row[tier]].append(key)
    return result


def statistics(catalog, plan=None):
    rows, terms = catalog["entries"], catalog["terms"]
    primary = {name for row in rows.values() for name in study_names(row, 7)}
    result = dict(minecraft=catalog["minecraft"], edition=catalog["edition"], total=len(rows),
                  byKind=Counter(map(kind, rows)), lookupOnly=sum(
                      r.get("use") == "lookup" for r in rows.values()),
                  qualified=sum("detail" in r for r in rows.values()),
                  distinctReferences=len({precise(k, r) for k, r in rows.items()}),
                  uniqueTerms=len(primary), termTracks=Counter(terms[t]["track"] for t in sorted(primary)),
                  conditionalNames=len(catalog["forms"]), termsIncludingForms=len(terms))
    for tier in LEVELS:
        labels = {row[tier] for row in rows.values()}
        counts = [len(ids) for ids in groups(rows, tier).values() if len(ids) > 1]
        result[tier] = dict(distinctTerms=len(labels),
                            changedByKind={k: sum(kind(i) == k and r[tier] != r["original"]
                                                  for i, r in rows.items()) for k in KINDS},
                            termBands=Counter(terms[n].get("level", terms[n]["track"]) for n in sorted(labels)),
                            sharedGroupsWithinKind=len(counts), sharedIdsWithinKind=sum(counts))
    if plan:
        result["contrasts"] = len(plan["contrasts"])
        result["pictureTargets"] = sum(len(s["examples"]) for s in plan["scenes"])
        result["nominatedTerms"] = len(plan["starts"])
        result["withPrerequisites"] = len(plan["requires"])
        result["study"] = {}
        for level in STAGES:
            choices = [recommend(catalog, plan, row, level) for row in rows.values()]
            result["study"][hsk.LEVELS[level - 1]] = dict(
                byId=Counter(mode for mode, _ in choices),
                distinctLabels=len({word for _, word in choices if word}),
                distinctNew=len({word for mode, word in choices if mode == "new"}))
    return result


def term_fields(terms, name):
    term = terms[name]
    if term["track"] == "hsk":
        evidence = f"HSK {term['level']} (#{term['wordId']})"
    else:
        evidence = hsk.EXTENSION_LABELS[term["track"]]
    return [name, " ".join(term["pinyin"]), term["english"], evidence]


def subtitle_rates(folder, terms):
    """Keep homographs together. Absence of a segmented entry isn't a zero rate."""
    if not folder:
        return {}
    root = folder.parent if folder.name == "New HSK (2025)" else folder
    path = root / "Scripts and data/SUBTLEX_CH_131210_CE.utf8"
    if not path.is_file():
        return {}
    counts = Counter()
    with path.open(encoding="utf-8-sig", newline="") as stream:
        for row in csv.DictReader(stream, delimiter="\t"):
            counts[row["Word"]] += int(row["WCount"])
    size = sum(counts.values())
    check(size > 0, "Empty SUBTLEX-CH file")
    return {t: round(counts[t] * 1_000_000 / size, 2) for t in terms if t in counts}


def build(catalog, objects, dest, hsk_dir=None, pictures=None):
    """Write all reports from the same verified snapshot, without fetching anything."""
    rows, terms, rules = (catalog[key] for key in ("entries", "terms", "rules"))
    plan = study_plan(catalog, read(PLAN))
    frames = picture_data(plan, pictures)
    rates = subtitle_rates(hsk_dir, terms)
    units = read(OBJECTS.parent / "classifiers.json")
    readings = catalog["detailReadings"]
    headings = ["类别", "注册编号", "原版名", "原版英文", "精确指称", "英文限定", "限定汉字拼音",
                "原名拼音", "原名词表", "原名量词", "量词拼音", "使用范围"]
    for title in TIERS.values():
        headings.extend(title + s for s in ("看图称呼", "拼音", "英文", "词表", "同类别共用此称呼的编号数"))
    headings.extend(["分组", "用词提示", "辨认用词"])
    if rates:
        headings.extend(["初级影视词频/百万", "中级影视词频/百万", "原名影视词频/百万"])
    index = {t: groups(rows, t) for t in TIERS}
    table, cards, shared, lessons = [], [], [], []
    for key in sorted(rows, key=lambda k: (tuple(KINDS).index(kind(k)), k)):
        row = rows[key]
        source, rule = objects[key], rules[row["rule"]]
        _, sounds, _, band = term_fields(terms, row["original"])
        use = "仅查询" if row.get("use") == "lookup" else "单一明确目标"
        detail_sounds = " ".join(sound for part in detail_parts(row) for sound in readings[part])
        unit = source["classifier"]
        values = [KINDS[kind(key)], key, row["original"], source["english"], precise(key, row),
                  row.get("detailEnglish", ""), detail_sounds, sounds, band, unit, units.get(unit, ""), use]
        for tier in TIERS:
            name = row[tier]
            values.extend(term_fields(terms, name))
            values.append(len(index[tier][kind(key), name]))
        values.extend([rule["title"], rule["note"], row.get("recognition", "")])
        if rates:
            values.extend(rates.get(row[t], "") for t in LEVELS)
        table.append(values)
        lesson = [key, precise(key, row)]
        for level in STAGES:
            mode, word = recommend(catalog, plan, row, level)
            lesson.extend((MODES[mode], word or ""))
        for tier in LEVELS:
            word = row[tier]
            lesson.extend((word, "、".join(plan["requires"].get(word, ()))))
        lessons.append(lesson)
        cards.append(dict(row, id=key, english=source["english"], classifier=unit,
                          reference=precise(key, row)))
    for tier, sets in index.items():
        for (k, name), ids in sets.items():
            if len(ids) > 1:
                shared.append([TIERS[tier], KINDS[k], name, len(ids),
                               " / ".join(precise(i, rows[i]) for i in ids), " ".join(ids)])
    conditional = []
    for tr, row in catalog["forms"].items():
        reference = precise(row["parent"], row)
        conditional.append([row["parent"], tr, reference, row["english"],
                            *term_fields(terms, row["beginner"]), *term_fields(terms, row["intermediate"])])
        cards.append(dict(row, id=tr, reference=reference, rule="form", use="conditional"))
    report = statistics(catalog, plan)
    if rates:
        report["subtitleMatches"] = len(rates)
    bands = hsk.listening_bands(read(hsk.LISTENING))
    payload = dict(version=catalog["minecraft"], terms=terms, rules=rules, entries=cards, plan=plan,
                   bands=bands,
                   detailReadings=readings, units=units,
                   kinds=KINDS, tiers=TIERS, tracks=hsk.EXTENSION_LABELS, rates=rates, summary=report)
    template = (hsk.ROOT / "tools/object_preview.html").read_text(encoding="utf-8")
    study_code = (hsk.ROOT / "tools/object_study.js").read_text(encoding="utf-8")
    check(template.count("/*STUDY*/") == 1, "Missing study code placeholder")
    template = template.replace("/*STUDY*/", study_code)
    check(template.count("/*CATALOG*/") == 1, "Missing catalog placeholder")
    check(template.count("/*FRAMES*/") == 1, "Missing picture placeholder")
    data = json.dumps(payload, ensure_ascii=False, separators=(",", ":")).replace("<", r"\u003c")
    html = template.replace("/*CATALOG*/", data).replace("/*FRAMES*/", json.dumps(frames))
    dest.mkdir(parents=True, exist_ok=True)
    (dest / "object-levels.html").write_text(html, encoding="utf-8")
    hsk.csv_file(dest / "object-levels.csv", headings, table)
    columns = ["注册编号", "精确指称"]
    for level in hsk.LEVELS:
        columns.extend((f"目标 HSK {level} 时的建议", f"目标 HSK {level} 时推荐的称呼"))
    columns.extend(("初级称呼", "初级先学词", "中级称呼", "中级先学词", "高级优先查对的原名", "原名先学词"))
    hsk.csv_file(dest / "object-plan.csv", columns, lessons)
    hsk.csv_file(dest / "conditional-names.csv", ["基础编号", "须确认的名称键", "精确指称", "原版英文",
                 "初级称呼", "初级拼音", "初级英文", "初级词表", "中级称呼", "中级拼音", "中级英文", "中级词表"],
                 conditional)
    hsk.csv_file(dest / "shared-names.csv", ["阶段", "类别", "称呼", "编号数", "精确指称", "注册编号"], shared)
    (dest / "object-audit.json").write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n",
                                            encoding="utf-8")
    return report


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--hsk", type=Path, help="Verify noun readings and IDs against New HSK (2025)")
    parser.add_argument("--registry", type=Path, help="Optional Fabric objects-registry.json export")
    parser.add_argument("--loom", type=Path, help="Verify localized names against a local fabric-loom cache")
    parser.add_argument("--pictures", type=Path, help="Embed the reviewed local learning scene screenshots")
    parser.add_argument("--out", type=Path, default=DEST)
    parser.add_argument("--check", action="store_true", help="Validate only, without writing reports")
    args = parser.parse_args()
    catalog, objects = read(SOURCE), read(OBJECTS)
    validate(catalog, objects, registry=read(args.registry) if args.registry else None, hsk_dir=args.hsk,
             loom=args.loom)
    if args.check:
        study = study_plan(catalog, read(PLAN))
        picture_data(study, args.pictures)
        summary = statistics(catalog, study)
    else:
        summary = build(catalog, objects, args.out, args.hsk, args.pictures)
    print(json.dumps(summary, ensure_ascii=False, indent=2))
