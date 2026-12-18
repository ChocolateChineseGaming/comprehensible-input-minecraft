"""Generate Mandarin vocabulary from the Fabric registry export and locally installed assets."""
import json
import re
import zipfile
from pathlib import Path
from pypinyin import Style, lazy_pinyin

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "src/main/resources/assets/comprehensible-input/language"
VERSION = re.search(r"^minecraft_version=(.*)$", (ROOT / "gradle.properties").read_text(), re.M)[1]
LOOM = Path.home() / ".gradle/caches/fabric-loom"
REGISTRY = ROOT / "build/run/clientGameTest/objects-registry.json"
OVERRIDES = json.loads((OUT / "pronunciation_overrides.json").read_text())


def pronunciation(text):
    result = lazy_pinyin(text, style=Style.TONE, errors=list, neutral_tone_with_five=False)
    for word, syllables in OVERRIDES.items():
        for match in re.finditer(word, text):
            result[match.start():match.end()] = syllables.split()
    assert len(result) == len(text), text
    return result


def classifier_rules():
    readings = json.loads((OUT / "classifiers.json").read_text())
    groups = json.loads((OUT / "classifier_rules.json").read_text())
    rules = {}
    for scope, entries in groups.items():
        rules[scope] = {}
        for unit, names in entries.items():
            if unit and unit not in readings:
                raise ValueError(f"Missing pinyin for {unit}")
            for name in names.split():
                if name in rules[scope]:
                    raise ValueError(f"Ambiguous {scope} classifier for {name}")
                rules[scope][name] = unit
    return rules


RULES = classifier_rules()


def classifier(kind, key):
    # A placed potted sapling is a pot arrangement. A sapling alone is a plant.
    if kind == "block" and key.startswith("potted_") and key.endswith("_sapling"):
        return "盆"
    if key in RULES[kind]:
        return RULES[kind][key]
    if key in RULES["exact"]:
        return RULES["exact"][key]
    return next((unit for suffix, unit in RULES["suffix"].items() if key.endswith(suffix)), "")


MASS = set("""air cave_air void_air water lava fire soul_fire stone cobblestone deepslate dirt coarse_dirt
rooted_dirt gravel clay grass short_grass tall_grass sand red_sand snow powder_snow ice packed_ice blue_ice
obsidian crying_obsidian bedrock netherrack end_stone granite andesite diorite sandstone red_sandstone
redstone coal charcoal lapis_lazuli raw_iron raw_copper raw_gold copper iron gold bread beef cooked_beef
cooked_chicken chicken porkchop cooked_porkchop rabbit cooked_rabbit mutton cooked_mutton cooked_cod cooked_salmon
beetroot_soup mushroom_stew rabbit_stew suspicious_stew rotten_flesh dried_kelp sugar wheat paper leather string
flint gunpowder sugar_cane bamboo bone_meal honeycomb tnt""".split())


def category(kind, key, info):
    if kind == "entity":
        if key.endswith(("boat", "raft", "minecart")):
            return "vehicle"
        return "creature" if info["group"] != "misc" else "entity"
    if info.get("use") in ("EAT", "DRINK"):
        return "food" if info["use"] == "EAT" else "drink"
    if key.endswith(("_pickaxe", "_axe", "_hoe", "_shovel", "_sword", "_spear")) or key in ("shears","brush","fishing_rod"):
        return "tool"
    if key.endswith(("_boat", "_raft", "minecart")):
        return "vehicle"
    if key.endswith(("_sapling", "_leaves", "_tulip", "_bush", "_grass", "_mushroom", "_roots", "_flower", "_vines")) or key in ("poppy","dandelion","bamboo","cactus","fern","wheat","sugar_cane","vine","kelp","sunflower"):
        return "plant"
    if key.endswith("_ore"):
        return "ore"
    if key.endswith(("_log", "_wood")):
        return "log"
    return "block" if kind == "block" or info.get("block") else "item"


def counted_english(key, english, measure):
    # Return the singular noun phrase. Pluralization acts on the head noun.
    if key.endswith("_planks"):
        return english.removesuffix("s")
    if key in ("cooked_cod", "cooked_salmon", "cooked_beef", "porkchop", "cooked_porkchop"):
        return english
    if key == "shears":
        return "pair of shears"
    if key == "leather_leggings":
        return "pair of leather pants"
    if key == "string":
        return "piece of string"
    if key.endswith("_fence"):
        return "section of " + english
    if key == "dried_kelp":
        return "sheet of dried kelp"
    if measure == "块" and (key.endswith(("_ore", "_wood", "_wool")) or key in
            ("stone", "deepslate", "cobbled_deepslate", "obsidian", "ice", "cobblestone",
             "granite", "diorite", "andesite", "dirt", "clay", "glass", "mud", "netherrack", "sandstone", "red_sandstone")):
        return "block of " + english
    unit = {"双": "pair", "碗": "bowl", "根": "stalk", "张": "sheet", "块": "piece"}[measure]
    return unit + " of " + english


def entry(path, info, zh, en):
    kind, key = path.split("/minecraft:")
    text, english = zh[info["translation"]], en[info["translation"]]
    measure = classifier(kind, key)
    mass = (kind != "entity" and key in MASS) or english.endswith((" Ore"," Wood"," Wool"," Glass"," Terracotta"," Concrete"," Powder"," Coral"," Copper"," Sandstone"," Carpet"," Dye"," Coral Block"," Ice"," Armor"))
    plural = english.endswith(("s","Leaves")) and not english.endswith(("Glass","Grass","Compass","Cactus","Fungus","Moss","Bus","Cross","Axolotls","Nautilus"))
    article = "" if mass or plural else ("an" if english[0].lower() in "aeiou" else "a")
    if english.startswith("TNT") and article:
        article = "a"
    row = dict(chinese=text, pinyin=pronunciation(text), english=english, article=article,
               category=category(kind, key, info), classifier=measure)
    if measure and (not article or key in ("glass", "mud") or key.endswith("_fence")):
        row["countEnglish"] = counted_english(key, english.lower(), measure)
    # The classifier already supplies the word for slice or pot in counted phrases.
    if measure == "盆":
        row["countChinese"] = text.removesuffix("盆栽")
    if key == "melon_slice":
        row["countChinese"] = text.removesuffix("片")
    if key == "powder_snow_bucket":
        row["countChinese"] = text.removesuffix("桶")
        row["countEnglish"] = "bucket of powder snow"
    if measure == "捆" and key == "hay_block":
        row["countChinese"] = text.removesuffix("捆")
    return row


def main():
    assets = LOOM / "assets"
    with zipfile.ZipFile(LOOM / VERSION / "minecraft-client.jar") as jar:
        en = json.loads(jar.read("assets/minecraft/lang/en_us.json"))
    index = max((assets / "indexes").glob(VERSION + "-*.json"), key=lambda f: f.stat().st_mtime)
    digest = json.loads(index.read_text())["objects"]["minecraft/lang/zh_cn.json"]["hash"]
    zh = json.loads((assets / "objects" / digest[:2] / digest).read_text())
    rows = {path:entry(path, info, zh, en) for path,info in json.loads(REGISTRY.read_text()).items()
            if "/minecraft:" in path}
    for path, row in rows.items():
        if "countChinese" in row and not row["chinese"].startswith(row["countChinese"]):
            raise ValueError(f"Counted form must align with the original pinyin: {path}")
        if row["classifier"] and not row["article"] and not row.get("countEnglish"):
            raise ValueError(f"Missing English count form: {path}")
    for scope, rules in RULES.items():
        keys = [path.split(":")[1] for path in rows
                if scope in ("exact", "suffix") or path.startswith(scope + "/")]
        for name in rules:
            if not (any(key.endswith(name) for key in keys) if scope == "suffix" else name in keys):
                raise ValueError(f"Unknown {scope} classifier target: {name}")
    (OUT / "objects.json").write_text("{\n" + ",\n".join(
        f'  "{k}": ' + json.dumps(v,ensure_ascii=False) for k,v in rows.items()) + "\n}\n")
    print(f"{VERSION}: {len(rows)} registry entries")


if __name__ == "__main__":
    main()
