"""Small offline checks for the Serena producer. Run with unittest discovery."""
import io
import json
from pathlib import Path
import shutil
import tempfile
from types import SimpleNamespace
import unittest
from unittest.mock import Mock, patch

import numpy as np
import soundfile as sf

import review_serena as review
import serena
import verify_serena


class SerenaTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        env = patch.multiple(serena, WORK=self.root, MASTERS=self.root / "masters",
                             PLAN=self.root / "full.json", PRIORITY=self.root / "priority.json")
        env.start()
        self.addCleanup(env.stop)
        self.slow = dict(text="我在挖沙子。", rate=15, pinyin="Wǒ zài wā shā zi".split())
        self.fast = dict(self.slow, rate=50)
        self.key = serena.key(self.slow)
        f = io.BytesIO()
        y = .2 * np.sin(np.arange(serena.HZ) * (2 * np.pi * 220 / serena.HZ))
        sf.write(f, y, serena.HZ, format="WAV", subtype="PCM_16")
        self.wav = f.getvalue()

    def test_model_upgrade_keeps_saved_audio_ids_and_invalidates_old_takes(self):
        phrase = dict(text="我用矛刺中了僵尸。", rate=50, pinyin="Wǒ yòng máo cì zhòng le jiāng shī".split())
        old = "pack_5f5825fac1b146fcf945215d3de23c18"
        self.assertEqual(serena.sound_id(phrase), old)
        self.assertNotEqual(serena.sound_id(dict(phrase, rate=15)), old)
        self.assertNotEqual("pack_" + serena.key(phrase), old)
        with patch.object(serena, "REVISION", serena.SOUND_NAMESPACE):
            serena.save(phrase, "take-0", self.wav, {"seed": 1})
            self.assertEqual("pack_" + serena.key(phrase), old)
        self.assertIsNone(serena.read_take(phrase, "take-0"))
        choice = {"take": "take-1", "sha256": serena.sha(self.wav)}
        (self.root / "choices.json").write_text(json.dumps({serena.key(phrase): choice}))
        self.assertEqual(serena.selected([phrase], {})[0]["id"], old)
        earlier = {(phrase["text"], phrase["rate"]): "beta-id"}
        self.assertEqual(serena.selected([phrase], earlier)[0]["id"], "beta-id")

    def test_hsk_four_tempo_preserves_words_and_the_beginner_gap(self):
        tempo = serena.study_tempo
        self.assertEqual(tempo("木剑", (.46, .4)), 1)
        self.assertEqual(tempo("我正在拆工作台。", (1.7, 1.5)), 1)
        self.assertEqual(tempo("我正在拆工作台。", (1., .9)), .84)
        self.assertAlmostEqual(tempo("我正在拆工作台。", (1.4, 1.2)), .91)
        self.assertEqual(tempo("我下船了。", (.74, .66), (.95, .68)), 1)
        self.assertEqual(tempo("我下船了。", (.75, .59), (.76, .74)), 1)

    @unittest.skipUnless(shutil.which("ffmpeg"), "FFmpeg needed for tempo adjustment")
    def test_paced_master_is_not_slowed_again_on_rebuild(self):
        serena.save(self.fast, "take-0", self.wav, {"seed": 1})
        k = serena.key(self.fast)
        choices = {k: {"take": "take-0", "sha256": serena.sha(self.wav)}}
        serena.pace_intermediate([self.fast], choices)
        self.assertLess(choices[k]["tempo"], 1.)
        (self.root / "choices.json").write_text(json.dumps(choices))
        serena.archive([self.fast])
        first = serena.read_take(self.fast, "master")
        self.assertGreater(len(first), len(self.wav))
        updated = json.loads((self.root / "choices.json").read_text())
        serena.pace_intermediate([self.fast], updated)
        self.assertEqual(updated[k], {"take": "master", "sha256": serena.sha(first)})
        serena.archive([self.fast])
        self.assertEqual(serena.read_take(self.fast, "master"), first)

    def test_inventory_preserves_replay_and_new_readings_but_rejects_conflicts(self):
        replay = dict(text="我在挖沙。", rate=15, pinyin=[])
        serena.PLAN.write_text(json.dumps([self.slow, replay]))
        serena.PRIORITY.write_text(json.dumps([self.slow, self.fast]))
        self.assertEqual(serena.plan(), [self.slow, self.fast, replay])
        self.assertNotEqual(self.key, serena.key(self.fast))
        changed = dict(self.slow, pinyin="Wǒ zài wā shǎ zi".split())
        self.assertNotEqual(self.key, serena.key(changed))
        serena.PRIORITY.write_text(json.dumps([changed]))
        with self.assertRaises(ValueError):
            serena.plan()

    def test_release_excludes_name_cards_and_legacy_exact_times(self):
        serena.PLAN.write_text(json.dumps([self.slow]))
        for text in ("木棍", "铁镐", "现在是下午两点整。", "现在是凌晨零点零二分。"):
            invalid = dict(text=text, rate=150, pinyin=["a"] * len(text.removesuffix("。")))
            serena.PRIORITY.write_text(json.dumps([invalid]))
            with self.assertRaisesRegex(ValueError, "Only complete sentences"):
                serena.plan()
        for text in ("现在是凌晨。", "我捡到了木棍。", "我点燃了篝火。", "我敲了钟。"):
            self.assertTrue(serena.release_sentence(text))

    def test_new_voice_keeps_old_ids_without_copying_audio(self):
        out = self.root / "choices.json"
        out.write_text("{}")
        with self.assertRaises(ValueError):
            serena.selected([self.slow], {})
        serena.save(self.slow, "take-0", self.wav, {"seed": 1})
        out.write_text(json.dumps({self.key: {"sha256": serena.sha(self.wav), "take": "take-0"}}))
        old = "pack_" + "1" * 32
        row, = serena.selected([self.slow], {(self.slow["text"], 15): old})
        self.assertEqual(row["id"], old)
        with self.assertRaises(ValueError):
            serena.encode(dict(row, sha256="stale"), self.root / "wrong.ogg")
        clip = self.root / "sound.ogg"
        serena.encode(row, clip)
        self.assertEqual(sf.info(clip).subtype, "VORBIS")
        self.assertEqual(sf.info(clip).samplerate, serena.HZ)
        sound = verify_serena.compare_audio(self.wav, clip.read_bytes())
        self.assertEqual(sound.seconds, 1.)
        self.assertGreater(sound.correlation, .95)
        wrong = io.BytesIO()
        sf.write(wrong, -serena.load_wav(self.wav), serena.HZ, format="WAV", subtype="PCM_16")
        with self.assertRaises(ValueError):
            verify_serena.compare_audio(wrong.getvalue(), clip.read_bytes())
        serena.archive([self.slow])
        self.assertEqual(serena.read_take(self.slow, "master"), self.wav)
        self.assertIsNone(serena.read_take(self.fast, "master"))
        (self.root / "rejected.json").write_text(json.dumps([serena.sha(self.wav)]))
        with self.assertRaises(ValueError):
            serena.selected([self.slow], {})
        (self.root / "take-0" / (self.key + ".wav")).write_bytes(b"partial")
        with self.assertRaises(ValueError):
            serena.chosen_audio(row)

    def test_speed_pair_is_selected_jointly_and_approval_is_pinned_to_bytes(self):
        def clip(seconds, score, name):
            return dict(seconds=seconds, score=score, flags=[], sha256=name)

        slow = dict(self.slow, key="a", options=[clip(1.0, .1, "one"), clip(1.5, .2, "two")])
        fast = dict(self.fast, key="b", options=[clip(1.2, .1, "three")])
        review.choose([slow, fast], {})
        self.assertEqual(slow["pick"]["sha256"], "two")
        review.choose([slow, fast], {"a": "one"})
        self.assertEqual(slow["pick"]["sha256"], "one")
        self.assertIn("separation", fast["review"])
        with self.assertRaises(ValueError):
            review.choose([slow, fast], {"a": "missing"})

    def test_padding_does_not_make_speech_count_as_slower(self):
        x = serena.load_wav(self.wav)
        durations = []
        for pad in (0, serena.HZ // 2):
            wave = io.BytesIO()
            clip = io.BytesIO()
            audio = np.pad(x, pad)
            sf.write(wave, audio, serena.HZ, format="WAV", subtype="PCM_16")
            # Use the shipping encoder settings. Vorbis can add a few milliseconds
            # around a sudden onset when there is silence before the first sample.
            sf.write(clip, audio, serena.HZ, format="OGG", subtype="VORBIS", compression_level=.32)
            sound = verify_serena.compare_audio(wave.getvalue(), clip.getvalue())
            self.assertAlmostEqual(sound.seconds, 1 + 2 * pad / serena.HZ)
            durations.append(sound.active_span)
        self.assertAlmostEqual(*durations, delta=.01)

    def test_long_internal_pause_does_not_count_as_slower_speech(self):
        x = serena.load_wav(self.wav)
        padded = np.r_[x[:12000], np.zeros(serena.HZ), x[12000:]]
        self.assertEqual(verify_serena.audible_windows(x), 100)
        self.assertEqual(verify_serena.audible_windows(padded), 100)

    def test_abnormally_long_take_cannot_win_just_by_being_slower(self):
        def candidate(seconds):
            flags, score = review.grade(self.slow, dict(seconds=seconds, pitch=225, gap=.1, match="text"))
            return dict(seconds=seconds, score=score, flags=flags)
        beginner = dict(self.slow, key="a", options=[candidate(1.05), candidate(6.29)])
        intermediate = dict(self.fast, key="b", options=[candidate(1.03)])
        review.choose([beginner, intermediate], {})
        self.assertEqual(beginner["pick"]["seconds"], 1.05)
        self.assertIn("separation", intermediate["review"])

    def test_trim_preserves_spacing_and_review_flags_long_internal_pauses(self):
        x = serena.load_wav(self.wav)
        y = serena.prepare(np.r_[np.zeros(24000), x, np.zeros(12000), x, np.zeros(24000)])
        self.assertTrue(2.6 < len(y) / serena.HZ < 2.8)
        self.assertLessEqual(max(abs(y)), .89)
        with self.assertRaises(ValueError):
            serena.prepare(np.zeros(serena.HZ))
        flags, _ = review.grade(self.slow, dict(seconds=2.5, gap=.5, pitch=221, match="text"))
        self.assertEqual(set(flags), {"slow", "pause"})
        self.assertEqual(review.match(self.slow, "我在挖土"), "check")
        self.assertEqual(review.match({"text": "石镐"}, "石稿"), "sounds")
        self.assertEqual(review.match({"text": "TNT"}, "T N T"), "text")
        calibration = dict(text="校频", pinyin=["jiào", "pín"])
        self.assertEqual(review.match(calibration, "笑频"), "check")
        self.assertEqual(review.match(calibration, "叫频"), "sounds")
        for hz in [160, 220, 500]:
            y = .2 * np.sin(np.arange(serena.HZ) * (2 * np.pi * hz / serena.HZ))
            self.assertAlmostEqual(review.pitch_estimate(y), hz, delta=5)

    def test_batch_uses_sequence_ids_and_checks_missing_or_duplicate_audio(self):
        model = Mock()
        params = [serena.settings(r, 1) for r in (self.slow, self.fast)]
        results = [SimpleNamespace(sequence_idx=i, audio=[i + 1], sample_rate=serena.HZ) for i in [1, 0]]
        model.batch_generate.return_value = results
        self.assertEqual([x.item() for x in serena.synthesize(model, params)], [1., 2.])
        self.assertEqual(model.batch_generate.call_args.kwargs["voices"], ["serena", "serena"])
        for invalid in [results[:1], results * 2]:
            model.batch_generate.return_value = invalid
            with self.assertRaises(ValueError):
                serena.synthesize(model, params)

    def test_retry_uses_the_requested_reading_without_modifying_game_text(self):
        row = dict(text="铁砧", rate=15, pinyin=["tiě", "zhēn"])
        self.assertEqual(serena.settings(row, 0)["tts_input"], "铁砧。")
        self.assertEqual(serena.settings(row, 1)["tts_input"], "铁针。")
        self.assertEqual(row["text"], "铁砧")
        fence = dict(text="栅栏", rate=15, pinyin=["zhà", "lán"])
        grille = dict(text="格栅", rate=15, pinyin=["gé", "shān"])
        self.assertEqual(serena.settings(fence, 1)["tts_input"], "栅栏。")
        self.assertEqual(serena.settings(grille, 1)["tts_input"], "格山。")
        self.assertEqual(serena.settings(self.slow, 1)["tts_input"], self.slow["text"])
        for lines in [json.dumps([self.key]), f"初级\t我在挖沙子。\tWǒ zài wā shā zi\t{self.key}\n"]:
            f = self.root / "to-record.txt"
            f.write_text(lines)
            self.assertEqual(serena.read_keys(f), {self.key})
        f.write_text("invalid")
        with self.assertRaises(ValueError):
            serena.read_keys(f)


if __name__ == "__main__":
    unittest.main()
