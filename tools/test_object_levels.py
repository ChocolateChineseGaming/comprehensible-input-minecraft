"""Regression checks for the teaching data. No installed game or HSK folder required."""
import csv
import json
import tempfile
import unittest
from copy import deepcopy
from pathlib import Path

if __package__:
    from . import object_levels as levels
else:
    import object_levels as levels


class TeachingNamesTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.catalog = levels.read(levels.SOURCE)
        cls.objects = levels.read(levels.OBJECTS)
        cls.rows = cls.catalog["entries"]
        cls.terms = cls.catalog["terms"]
        cls.design = levels.read(levels.PLAN)
        cls.plan = levels.study_plan(cls.catalog, cls.design)

    def labels(self, key):
        return tuple(self.rows[key][t] for t in levels.TIERS)

    def test_complete_local_snapshot(self):
        levels.validate(self.catalog, self.objects)
        report = levels.statistics(self.catalog)
        self.assertEqual(report["byKind"], {"item": 1686, "block": 1311, "entity": 163})
        self.assertEqual(report["total"], 3160)
        self.assertEqual(report["total"], report["distinctReferences"])
        self.assertEqual(report["conditionalNames"], 82)

    def test_every_use_of_every_entry(self):
        for key, row in self.rows.items():
            ref = levels.precise(key, row)
            for tier in (*levels.TIERS, "advanced"):
                for purpose in levels.PRECISE:
                    self.assertEqual(levels.resolve_name(self.catalog, key, tier, purpose=purpose,
                                                         candidates=[key]), ref, (key, purpose))
                def focus(*ids):
                    return levels.resolve_name(self.catalog, key, tier, purpose="focus", candidates=ids)
                self.assertIsNone(focus())
                self.assertIsNone(focus(key, key))
                self.assertIsNone(focus("other:unknown"))
                if row.get("use") == "lookup":
                    self.assertIsNone(focus(key))
                else:
                    if tier == "advanced":
                        expected = row["recognition"] if row.get("detail") == "植株" else row["original"]
                    else:
                        expected = row[tier]
                    self.assertEqual(focus(key), expected, key)
                    self.assertEqual(focus(key, "other:unknown"), ref, key)

    def test_shared_labels_are_not_keys(self):
        for tier in levels.TIERS:
            for ids in levels.groups(self.rows, tier).values():
                if len(ids) < 2:
                    continue
                names = [levels.resolve_name(self.catalog, key, tier, purpose="comparison") for key in ids]
                self.assertEqual(len(set(names)), len(ids))
                for key, expected in zip(ids, names):
                    if self.rows[key].get("use") != "lookup":
                        self.assertEqual(levels.resolve_name(self.catalog, key, tier, purpose="focus",
                                                             candidates=ids), expected)
        for group, count in (("music", 23), ("template", 19), ("spawn", 89)):
            self.assertEqual(sum(r["rule"] == group for r in self.rows.values()), count)
        self.assertEqual(self.rows["item/minecraft:music_disc_cat"]["detail"], "C418 - cat")
        self.assertEqual(self.rows["block/minecraft:oak_wall_sign"]["detail"], "墙挂式")
        self.assertEqual(self.rows["block/minecraft:oak_sign"]["detail"], "立式")

    def test_familiar_objects_and_special_forms(self):
        examples = {
            "item/minecraft:oak_log": ("木头", "木头"),
            "block/minecraft:birch_log": ("木头", "木头"),
            "block/minecraft:oak_planks": ("木板", "木板"),
            "item/minecraft:oak_wood": ("木块", "木块"),
            "block/minecraft:oak_sapling": ("树苗", "树苗"),
            "item/minecraft:stripped_oak_wood": ("去皮的木块", "去皮的木块"),
            "block/minecraft:granite": ("石头", "石头"),
            "item/minecraft:sandstone": ("石头", "石头"),
            "block/minecraft:oak_door": ("门", "木门"),
            "block/minecraft:oak_fence_gate": ("栅栏门", "木栅栏门"),
            "block/minecraft:oak_trapdoor": ("活板门", "木活板门"),
            "item/minecraft:oak_hanging_sign": ("悬挂式牌子", "悬挂式牌子"),
            "item/minecraft:white_wool": ("羊毛", "白色羊毛"),
            "item/minecraft:red_banner": ("旗子", "红色的旗子"),
            "block/minecraft:blue_stained_glass_pane": ("玻璃板", "蓝色的玻璃板"),
            "item/minecraft:oak_leaves": ("树叶", "树叶"),
            "block/minecraft:mangrove_leaves": ("树叶", "树叶"),
            "block/minecraft:red_candle_cake": ("插着蜡烛的蛋糕", "插着红色蜡烛的蛋糕"),
            "block/minecraft:dragon_head": ("龙的头", "龙首"),
            "item/minecraft:iron_pickaxe": ("镐子", "铁镐"),
            "item/minecraft:iron_axe": ("斧头", "铁斧"),
            "item/minecraft:apple": ("苹果", "苹果"),
            "item/minecraft:golden_apple": ("金苹果", "金苹果"),
            "item/minecraft:enchanted_golden_apple": ("附魔金苹果", "附魔金苹果"),
            "item/minecraft:potato": ("土豆", "土豆"),
            "item/minecraft:baked_potato": ("烤土豆", "烤土豆"),
            "item/minecraft:poisonous_potato": ("有毒的土豆", "有毒的土豆"),
            "block/minecraft:potatoes": ("种着的土豆", "种着的土豆"),
            "item/minecraft:cookie": ("饼干", "饼干"),
            "item/minecraft:oak_sign": ("牌子", "牌子"),
            "block/minecraft:poppy": ("花", "花"),
            "block/minecraft:potted_poppy": ("盆栽", "开花的盆栽"),
            "entity/minecraft:chicken": ("鸡", "鸡"),
            "item/minecraft:chicken": ("生鸡肉", "生鸡肉"),
            "item/minecraft:cooked_chicken": ("熟鸡肉", "熟鸡肉"),
            "item/minecraft:cod": ("生鱼", "生鳕鱼"),
            "item/minecraft:cooked_cod": ("熟鱼", "熟鳕鱼"),
            "entity/minecraft:cod": ("鱼", "鳕鱼"),
            "item/minecraft:cod_bucket": ("装着鱼的桶", "鳕鱼桶"),
            "item/minecraft:bucket": ("空桶", "铁桶"),
            "item/minecraft:water_bucket": ("装着水的桶", "水桶"),
            "block/minecraft:water": ("水", "水"),
            "item/minecraft:iron_ore": ("矿石", "铁矿石"),
            "item/minecraft:deepslate_iron_ore": ("矿石", "铁矿石"),
            "item/minecraft:raw_iron": ("粗铁", "粗铁"),
            "item/minecraft:iron_ingot": ("铁锭", "铁锭"),
            "item/minecraft:iron_block": ("铁块", "铁块"),
        }
        for key, expected in examples.items():
            self.assertEqual(self.labels(key), expected, key)

    def test_preserve_state_and_shape_across_families(self):
        for key, row in self.rows.items():
            name = key.split(":")[1]
            for label in self.labels(key):
                if name.endswith("_ore"):
                    self.assertIn("矿石", label, key)
                if name.startswith("stripped_"):
                    self.assertIn("去皮", label, key)
                if name.startswith("infested_"):
                    self.assertIn("虫蚀", label, key)
                if name.startswith("potted_"):
                    self.assertIn("盆", label, key)
                if name.startswith("dead_") and "coral" in name:
                    self.assertIn("失活", label, key)
                if name.endswith("_bucket"):
                    self.assertIn("桶", label, key)
                    self.assertNotIn(label, ("桶", "空桶", "铁桶"))
                if name.endswith(("_chest_boat", "_chest_raft")):
                    self.assertIn("箱子", label, key)
                for suffix, word in (("_stairs", "楼梯"), ("_slab", "台阶"),
                                     ("_spawn_egg", "刷怪蛋"), ("_glass_pane", "玻璃板"),
                                     ("_concrete_powder", "粉末"), ("_candle_cake", "蛋糕")):
                    if name.endswith(suffix):
                        self.assertIn(word, label, key)
            if name.startswith("waxed_"):
                self.assertIn("涂蜡", row["intermediate"], key)

    def test_guarded_forms_require_their_own_key_and_parent(self):
        key = "item/minecraft:potion"
        self.assertIsNone(levels.resolve_name(self.catalog, key, "beginner",
                                             purpose="focus", candidates=[key]))
        for tr, row in self.catalog["forms"].items():
            parent = row["parent"]
            for tier in levels.TIERS:
                self.assertEqual(levels.resolve_name(self.catalog, parent, tier, form=tr, purpose="focus",
                                                     candidates=[parent]), row[tier])
                self.assertEqual(levels.resolve_name(self.catalog, parent, tier, form=tr),
                                 "物品 · " + row["original"])
                if tr.endswith(".water"):
                    self.assertIn("水", row[tier])
                    self.assertNotIn("药", row[tier])
        with self.assertRaises(ValueError):
            levels.resolve_name(self.catalog, "item/minecraft:apple", "beginner",
                                form="item.minecraft.potion.effect.water")
        with self.assertRaises(KeyError):
            levels.resolve_name(self.catalog, key, "beginner", form="item.minecraft.potion.effect.unknown")
        with self.assertRaises(KeyError):
            levels.resolve_name(self.catalog, "item/mod:oak_log", "beginner")

    def test_pinyin_and_noun_senses(self):
        for name, sounds in {
            "木头": "mù tou", "斧头": "fǔ tou", "种子": "zhǒng zi", "种着的土豆": "zhòng zhe de tǔ dòu",
            "白桦原木": "bái huà yuán mù", "云杉木": "yún shān mù", "石头": "shí tou",
            "胡萝卜": "hú luó bo", "花岗岩": "huā gāng yán", "干海带": "gān hǎi dài",
            "切石机": "qiē shí jī", "玻璃": "bō li", "音乐唱片": "yīn yuè chàng piàn",
            "结果的西瓜茎": "jiē guǒ de xī guā jīng", "蘑菇": "mó gu", "水瓶": "shuǐ píng",
            "钻石头盔": "zuàn shí tóu kuī", "告示牌": "gào shi pái", "菌柄": "jùn bǐng",
            "曲奇": "qū qí", "旋风人": "xuàn fēng rén", "锻造模板": "duàn zào mú bǎn",
        }.items():
            self.assertEqual(self.terms[name]["pinyin"], sounds.split(), name)
        for name, term in self.terms.items():
            if name.endswith("头盔"):
                self.assertEqual(term["pinyin"][-2:], ["tóu", "kuī"], name)
        for name, expected in {"花": (359, "2"), "冰": (530, "3"), "牛": (785, "3"),
                               "土": (1753, "4"), "木头": (2787, "5"), "门": (400, "2")}.items():
            term = self.terms[name]
            self.assertEqual((term["wordId"], term["level"]), expected)
        self.assertEqual(self.terms["原木"]["track"], "game")
        self.assertEqual(self.terms["胡萝卜"]["track"], "everyday")
        self.assertNotIn("level", self.terms["金苹果"])

    def test_every_level_and_unknown_word_budget(self):
        for key, row in self.rows.items():
            for level in levels.STAGES:
                options = self.labels(key)[:1] if level <= 3 else self.labels(key)
                if level > 6:
                    optional = row.get("recognition")
                    if optional:
                        options += (optional,)
                    if row.get("detail") != "植株":
                        options += (row["original"],)
                for allow in (False, True):
                    mode, word = levels.recommend(self.catalog, self.plan, row, level, allow_new=allow)
                    if row.get("use") == "lookup":
                        self.assertEqual((mode, word), ("lookup", None), key)
                        continue
                    if not word:
                        self.assertEqual(mode, "wait", key)
                        continue
                    self.assertIn(word, options, key)
                    if mode == "within":
                        self.assertIn(self.terms[word]["level"], levels.hsk.LEVELS[:level], key)
                    else:
                        self.assertTrue(allow, key)
                        self.assertEqual(mode, "new", key)
                        self.assertLessEqual(self.plan["starts"][word], level, key)
                        for base in self.plan["requires"].get(word, []):
                            self.assertIn(self.terms[base].get("level"), levels.hsk.LEVELS[:level], key)
                known = levels.recommend(self.catalog, self.plan, row, level, known=options)
                expected = ("lookup", None) if row.get("use") == "lookup" else ("known", options[-1])
                self.assertEqual(known, expected, key)
        for row in self.catalog["forms"].values():
            for level in levels.STAGES:
                self.assertEqual(levels.recommend(self.catalog, self.plan, row, level, known=self.terms),
                                 ("conditional", None))

    def test_learning_progress_does_not_change_word_ids_or_invent_facts(self):
        def choose(name, goal, *known, allow=True):
            return levels.recommend(self.catalog, self.plan, self.rows["item/minecraft:" + name],
                                    goal, known=known, allow_new=allow)

        self.assertEqual(choose("oak_log", 1), ("new", "木头"))
        self.assertEqual(choose("oak_log", 1, allow=False), ("wait", None))
        self.assertEqual(choose("oak_log", 4), ("new", "木头"))
        self.assertEqual(choose("oak_log", 4, "木头"), ("known", "木头"))
        self.assertEqual(choose("oak_log", 4, "木头", allow=False), ("known", "木头"))
        self.assertEqual(choose("oak_log", 5, allow=False), ("within", "木头"))
        self.assertEqual(choose("oak_log", 6), ("within", "木头"))
        self.assertEqual(choose("oak_log", "7-9"), ("new", "原木"))
        self.assertEqual(choose("red_banner", 4), ("new", "旗子"))
        self.assertEqual(choose("red_banner", 4, "旗子"), ("new", "红色的旗子"))
        self.assertEqual(choose("white_wool", 6), ("new", "羊毛"))
        self.assertEqual(choose("white_wool", 6, "羊毛"), ("new", "白色羊毛"))
        self.assertEqual(choose("poisonous_potato", 3), ("wait", None))
        self.assertEqual(choose("poisonous_potato", 3, "土豆"), ("new", "有毒的土豆"))
        self.assertEqual(choose("poisonous_potato", 6, "土豆", allow=False), ("wait", None))
        self.assertEqual(choose("milk_bucket", 4), ("wait", None))
        self.assertEqual(choose("milk_bucket", 4, "空桶"), ("new", "装着奶的桶"))
        self.assertEqual(choose("milk_bucket", 4, "装着奶的桶"), ("new", "奶桶"))
        self.assertEqual(choose("music_disc_cat", 3), ("new", "唱片"))
        self.assertEqual(choose("music_disc_cat", 6, allow=False), ("wait", None))
        self.assertEqual(self.terms["唱片"]["level"], "7-9")
        self.assertEqual(choose("music_disc_cat", "7-9", allow=False), ("within", "唱片"))
        self.assertEqual(choose("oak_log", "7-9", "原木"), ("new", "橡木原木"))
        self.assertEqual(choose("calibrated_sculk_sensor", "7-9"), ("wait", None))
        for invalid in [0, 8, 9]:
            with self.assertRaisesRegex(ValueError, "learning level"):
                choose("apple", invalid)

    def test_log_labels_stay_familiar_until_the_advanced_band(self):
        labels = {"log": ("木头", "原木"), "debarked_log": ("去皮的木头", "去皮原木")}
        for rule, (common, optional) in labels.items():
            rows = {k: v for k, v in self.rows.items() if v["rule"] == rule}
            self.assertEqual(len(rows), 20)
            self.assertEqual(self.plan["starts"][optional], 7)
            for key, row in rows.items():
                self.assertEqual(self.labels(key), (common, common))
                for level in range(1, 7):
                    for known in ((), (common,), (common, optional, row["original"])):
                        mode, name = levels.recommend(self.catalog, self.plan, row, level, known=known)
                        self.assertIn(name, (None, common), (key, level, mode))
                self.assertEqual(levels.resolve_name(self.catalog, key, "intermediate", purpose="focus",
                                                     candidates=[key]), common)
                self.assertEqual(levels.resolve_name(self.catalog, key, "intermediate", purpose="comparison"),
                                 levels.precise(key, row))

    def test_species_and_materials_do_not_replace_useful_descriptions(self):
        labels = {"木板", "木块", "去皮的木块", "树苗", "树叶"}
        colours = {"红色的树叶", "橙色的树叶", "黄色的树叶"}
        for key, row in self.rows.items():
            basic, mid = self.labels(key)
            if basic in labels:
                self.assertIn(mid, {basic} | (colours if basic == "树叶" else set()), key)
        for kind in ("item", "block"):
            for name in ("chiseled_sandstone", "chiseled_red_sandstone", "chiseled_deepslate", "chiseled_tuff"):
                key = f"{kind}/minecraft:{name}"
                row = self.rows[key]
                self.assertEqual(self.labels(key), ("石头", "有图案的石头"))
                for level, expected in ((5, "石头"), (6, "有图案的石头")):
                    for known in ((), (row["recognition"], row["original"])):
                        self.assertEqual(levels.recommend(self.catalog, self.plan, row, level,
                                                          known=known)[1], expected, key)
                self.assertEqual(levels.resolve_name(self.catalog, key, "intermediate", purpose="comparison"),
                                 levels.precise(key, row))

    def test_keep_crops_separate_from_harvests_and_food_states(self):
        for name, common, specific in [
            ("wheat", "种着的小麦", "小麦植株"),
            ("potatoes", "种着的土豆", "马铃薯植株"),
            ("carrots", "种着的胡萝卜", "胡萝卜植株"),
            ("beetroots", "种着的甜菜", "甜菜植株")
        ]:
            key = "block/minecraft:" + name
            row = self.rows[key]
            self.assertEqual(self.labels(key), (common, common))
            for level in levels.STAGES:
                # Even if the harvested item's name is familiar, it cannot
                # stand alone as the teaching label for a crop in the ground.
                for known in ((), (row["original"],), self.terms):
                    _, label = levels.recommend(self.catalog, self.plan, row, level, known=known)
                    self.assertIn(label, (None, common) if level < 7 else (None, common, specific))
                self.assertEqual(levels.recommend(self.catalog, self.plan, row, level, known=self.terms),
                                 ("known", specific if level == 7 else common))
            self.assertIn("植株", levels.resolve_name(self.catalog, key, "advanced", purpose="lookup"))

        for item, word in [("potato", "土豆"), ("baked_potato", "烤土豆"), ("poisonous_potato", "有毒的土豆"),
                           ("cookie", "饼干"), ("oak_sign", "牌子"), ("oak_hanging_sign", "悬挂式牌子")]:
            key = "item/minecraft:" + item
            row = self.rows[key]
            for level in range(1, 7):
                self.assertEqual(levels.recommend(self.catalog, self.plan, row, level, known=self.terms),
                                 ("known", word), key)
            self.assertIn(row["original"], levels.resolve_name(self.catalog, key, "intermediate", purpose="comparison"))

    def test_plan_rejects_unreachable_or_invalid_suggestions(self):
        for broken, reason in [
            (lambda d: d["introduce"]["2"].append("木头"), "Duplicated"),
            (lambda d: d["requires"].update({"木头": ["原木"]}), "Cyclic"),
            (lambda d: d["requires"].update({"木头": ["树苗"]}), "not available"),
            (lambda d: d["requires"].update({"奶桶": ["空桶"]}), "Unreachable"),
            (lambda d: d["contrasts"][0]["ids"].append("item/mod:log"), "contrast"),
            (lambda d: d["scenes"][0]["examples"][0].update(box=[12, 0, 94, 10]), "Invalid target"),
        ]:
            design = deepcopy(self.design)
            broken(design)
            with self.assertRaisesRegex(ValueError, reason):
                levels.study_plan(self.catalog, design)

    def test_contrasts_and_picture_evidence(self):
        for group in self.plan["contrasts"]:
            ids = group["ids"]
            names = [levels.resolve_name(self.catalog, k, "beginner", purpose="focus", candidates=ids)
                     for k in ids]
            self.assertEqual(names, [levels.precise(k, self.rows[k]) for k in ids])
            self.assertEqual(len(set(names)), len(ids))
        examples = [e for scene in self.plan["scenes"] for e in scene["examples"]]
        self.assertEqual(len(examples), 32)
        self.assertEqual(len(self.plan["frames"]), 12)
        counts = [sum(levels.recommend(self.catalog, self.plan, self.rows[e["id"]], level)[1]
                      is not None for e in examples) for level in levels.STAGES]
        self.assertEqual(counts, [11, 16, 24, 27, 29, 30, 30])
        self.assertEqual(levels.picture_data(self.plan, None), {})
        with tempfile.TemporaryDirectory() as tmp:
            name = next(iter(self.plan["frames"]))
            (Path(tmp) / (name + ".png")).write_bytes(b"other image")
            with self.assertRaisesRegex(ValueError, "Review target locations"):
                levels.picture_data(self.plan, Path(tmp))

    def test_prevent_silent_regressions(self):
        with self.assertRaisesRegex(ValueError, "Duplicate"):
            json.loads('{"a": 1, "a": 2}', object_pairs_hook=levels.unique_object)
        with self.assertRaisesRegex(ValueError, "Unreviewed"):
            levels.validate(self.catalog, {**self.objects, "item/mod:apple": {}})
        key = "block/minecraft:oak_wall_sign"
        duplicate = dict(self.rows[key], detail="立式")
        with self.assertRaisesRegex(ValueError, "Ambiguous"):
            levels.validate(dict(self.catalog, entries={**self.rows, key: duplicate}), self.objects)
        damaged = dict(self.terms["木头"], pinyin=["mù"])
        with self.assertRaisesRegex(ValueError, "Alignment"):
            levels.validate(dict(self.catalog, terms={**self.terms, "木头": damaged}), self.objects)

    def test_offline_exports(self):
        with tempfile.TemporaryDirectory() as tmp:
            out = Path(tmp)
            levels.build(self.catalog, self.objects, out)
            for filename, count in (("object-levels.csv", 3160), ("conditional-names.csv", 82)):
                with (out / filename).open(encoding="utf-8-sig", newline="") as stream:
                    headings, *rows = csv.reader(stream)
                self.assertEqual(len(rows), count)
                self.assertTrue(all(len(r) == len(headings) for r in rows))
                self.assertEqual(len({r[1] for r in rows}), count)
            with (out / "object-plan.csv").open(encoding="utf-8-sig", newline="") as stream:
                headings, *rows = csv.reader(stream)
            self.assertEqual(len(rows), len(self.rows))
            self.assertEqual({row[0] for row in rows}, set(self.rows))
            for values in rows:
                self.assertEqual(len(values), len(headings))
                row = self.rows[values[0]]
                for level in levels.STAGES:
                    mode, word = levels.recommend(self.catalog, self.plan, row, level)
                    self.assertEqual(values[2*level:2*level+2], [levels.MODES[mode], word or ""])
            html = (out / "object-levels.html").read_text(encoding="utf-8")
            self.assertNotIn("/*CATALOG*/", html)
            self.assertNotIn("/*STUDY*/", html)
            self.assertNotIn("/*FRAMES*/", html)
            self.assertIn("const frames = {};", html)
            self.assertIn("img-src data:", html)
            self.assertIn("item/minecraft:oak_log", html)
            self.assertIn("item.minecraft.potion.effect.water", html)
            self.assertIn("connect-src 'none'", html)
            self.assertNotIn("file://", html)
            self.assertNotIn("<script src=", html)


if __name__ == "__main__":
    unittest.main()
