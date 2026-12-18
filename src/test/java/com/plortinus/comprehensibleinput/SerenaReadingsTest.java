package com.plortinus.comprehensibleinput;

import com.plortinus.comprehensibleinput.SentenceLibrary.Sentence;
import com.plortinus.comprehensibleinput.Vocabulary.Event;
import com.plortinus.comprehensibleinput.VoicePack.Reading;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import static com.plortinus.comprehensibleinput.Action.*;
import static com.plortinus.comprehensibleinput.LearningLevel.*;
import static org.junit.jupiter.api.Assertions.*;

class SerenaReadingsTest {
	private final SentenceLibrary library = SentenceLibrary.load();
	private final Vocabulary vocabulary = new Vocabulary();
	private final LearnerNarration learner = new LearnerNarration(library, vocabulary);

	@Test void everyGradedCoreVariantAndRideChangeHasItsOwnSpeed() {
		var script = ReleaseReadings.collect(library, vocabulary);
		for (var level : List.of(BEGINNER, INTERMEDIATE)) {
			for (var group : library.actions().values()) for (var original : group) {
				var line = learner.core(original, null, level);
				assertEquals(line.pinyin(), script.get(new Reading(line.chinese(), level.speechRate)), line::chinese);
			}
			for (var action : Action.values()) if (action.vehicleChange()) {
				var line = LearnerNarration.vehicleChange(action, level);
				assertEquals(line.pinyin(), script.get(new Reading(line.chinese(), level.speechRate)));
				assertEquals(line, learner.describe(new LearnerNarration.Observation(line, null), level));
			}
			var rowing = learner.movement(ROW_BOAT, level);
			assertEquals("huá", rowing.pinyin().get(rowing.chinese().indexOf("划")));
			assertEquals(rowing.pinyin(), script.get(new Reading(rowing.chinese(), level.speechRate)));
		}
	}

	@Test void retiredPhrasingsRetainTheirOldReadingsForHistoryOnly() {
		var script = ReleaseReadings.collect(library, vocabulary);
		for (var line : List.of("我穿着护腿。", "我做了镐子。", "我在挖矿石。"))
			assertTrue(script.containsKey(new Reading(line, BEGINNER.speechRate)));
		assertTrue(script.containsKey(new Reading("我正在破坏工作台。", INTERMEDIATE.speechRate)));
		for (String text : List.of("我捡到了一粒小麦种子。", "我丢下了一粒小麦种子。",
				"我扔出了一粒小麦种子。", "我捡起了一粒小麦种子。"))
			assertTrue(script.containsKey(new Reading(text, SystemVoices.NORMAL_RATE)), text);
		for (String text : List.of("我捡到了花丛。", "我扔出了花丛。"))
			assertTrue(script.containsKey(new Reading(text, BEGINNER.speechRate)), text);
		for (String text : List.of("我把野花簇捡起来了。", "我把野花簇扔出去了。"))
			assertTrue(script.containsKey(new Reading(text, INTERMEDIATE.speechRate)), text);
		assertEquals("我拿着甘蔗。", vocabulary.render(new Event(HOLD, "item/minecraft:sugar_cane", 1), 0).chinese());
	}

	@Test void stateChangesKeepTheSameWordsAtBothSpeakingRates() {
		var script = ReleaseReadings.collect(library, vocabulary);
		for (var action : List.of(HURT, DEATH, RESPAWN, WAKE_UP)) {
			var line = LearnerNarration.playerState(action);
			assertEquals(action, line.action());
			assertEquals(line.chinese(), String.join("", line.characters()) + "。");
			for (var level : List.of(BEGINNER, INTERMEDIATE)) {
				assertEquals(line, learner.describe(new LearnerNarration.Observation(line, null), level));
				assertEquals(line.pinyin(), script.get(new Reading(line.chinese(), level.speechRate)));
			}
		}
		assertEquals("chóng", LearnerNarration.playerState(RESPAWN).pinyin().get(1));
	}

	@Test void flowerPickingAndSeedResultsHaveExactTextForTheNextVoiceExport() {
		var script = ReleaseReadings.collect(library, vocabulary);
		var priority = SerenaReadings.collect(library, vocabulary);
		int flowers = 0;
		for (String key : vocabulary.keys()) {
			if (Vocabulary.removedPlant(key, false) != PICK_FLOWER) continue;
			flowers++;
			var picked = new Event(PICK_FLOWER, key, 1);
			for (var level : List.of(BEGINNER, INTERMEDIATE)) {
				var line = learner.event(picked, level, vocabulary.render(picked, 0));
				assertEquals(line.pinyin(), script.get(new Reading(line.chinese(), level.speechRate)), key);
			}
		}
		assertEquals(26, flowers);
		for (var event : List.of(new Event(CRAFT, "item/minecraft:melon_seeds", 1),
				new Event(CRAFT, "item/minecraft:pumpkin_seeds", 4))) {
			for (var level : List.of(BEGINNER, INTERMEDIATE)) {
				var line = learner.event(event, level, vocabulary.render(event, 0));
				assertEquals(line.pinyin(), script.get(new Reading(line.chinese(), level.speechRate)));
			}
		}
		for (String key : List.of("lily_of_the_valley", "blue_orchid", "azure_bluet", "wheat_seeds",
				"melon_seeds", "pumpkin_seeds", "beetroot_seeds", "torchflower_seeds")) {
			for (Action action : List.of(HOLD, HAVE)) {
				var event = new Event(action, "item/minecraft:" + key, 4);
				for (int i = 0; i < vocabulary.variantCount(event); i++) {
					var line = vocabulary.render(event, i);
					assertFalse(priority.containsKey(new Reading(line.chinese(), SystemVoices.NORMAL_RATE)), key);
				}
			}
		}
	}

	@Test void placementScriptsUseOnlyValidEvidenceForEachBlock() {
		var script = SerenaReadings.collect(library, vocabulary);
		for (String key : vocabulary.keys()) {
			for (var evidence : Vocabulary.placements(key)) {
				var event = new Event(PLACE, key, 1).withPlacement(evidence);
				assertTrue(vocabulary.supports(event));
				for (var level : List.of(BEGINNER, INTERMEDIATE)) {
					var line = learner.event(event, level, vocabulary.render(event, 0));
					assertEquals(line.pinyin(), script.get(new Reading(line.chinese(), level.speechRate)), line::chinese);
				}
			}
		}
	}

	@Test void priorityReadingsFollowTheGameIncludingStacksAndAlternatePhrasings() {
		var script = SerenaReadings.collect(library, vocabulary);
		for (var level : List.of(BEGINNER, INTERMEDIATE)) {
			for (var event : List.of(new Event(PLACE, "block/minecraft:flowering_azalea_leaves", 1),
					new Event(PLACE, "block/minecraft:mangrove_propagule", 1),
					new Event(TAKE_OUT, "item/minecraft:bone_meal", 1),
					new Event(TAKE_OUT, "item/minecraft:iron_nugget", 1))) {
				assertTrue(vocabulary.supports(event));
				for (int i = 0; i < vocabulary.variantCount(event); i++) {
					var line = learner.event(event, level, vocabulary.render(event, i));
					assertEquals(line.pinyin(), script.get(new Reading(line.chinese(), level.speechRate)), line::chinese);
				}
			}
			for (var sample : learner.examples(level))
				assertEquals(sample.pinyin(), script.get(new Reading(sample.chinese(), level.speechRate)));
			for (var action : List.of(PICKUP, DROP)) {
				for (int count : List.of(1, 4)) {
					var event = new Event(action, "item/minecraft:wildflowers", count);
					for (int i = 0; i < vocabulary.variantCount(event); i++) {
						var line = learner.event(event, level, vocabulary.render(event, i));
						assertEquals(line.pinyin(), script.get(new Reading(line.chinese(), level.speechRate)));
					}
				}
			}
		}
		for (int count : List.of(1, 2, 64)) {
			var held = new Event(HOLD, "item/minecraft:birch_log", count);
			for (int i = 0; i < vocabulary.variantCount(held); i++) {
				var line = vocabulary.render(held, i);
				assertFalse(script.containsKey(new Reading(line.chinese(), SystemVoices.NORMAL_RATE)));
			}
		}
	}

	@Test void survivalStorageAndEquipmentUseTheExactReadingAtEachLevel() {
		var script = SerenaReadings.collect(library, vocabulary);
		var events = new java.util.ArrayList<Event>();
		for (String key : List.of("bow", "white_bed", "pumpkin", "poppy", "dandelion", "melon_slice",
				"wooden_axe", "stone_axe", "wooden_sword", "spider_eye", "wheat_seeds", "melon_seeds")) {
			for (Action action : List.of(STORE, TAKE_OUT)) {
				events.add(new Event(action, "item/minecraft:" + key, 1));
				if (key.endsWith("seeds")) events.add(new Event(action, "item/minecraft:" + key, 12));
			}
		}
		for (String key : List.of("iron_helmet", "iron_chestplate", "leather_boots", "copper_leggings",
				"wooden_sword", "stone_pickaxe", "copper_spear", "iron_axe", "golden_hoe", "diamond_shovel"))
			for (Action action : List.of(CRAFT, PICKUP, DROP, STORE, TAKE_OUT))
				events.add(new Event(action, "item/minecraft:" + key, 1));
		events.add(new Event(OFFHAND, "item/minecraft:bow", 1));
		events.add(new Event(FINISH_REMOVE, "block/minecraft:flower_pot", 1));
		// Check the registry independently of the recording list. A new bucket needs
		// a natural description and the matching recording at each learning level.
		for (String key : vocabulary.keys()) {
			if (key.equals("item/minecraft:honey_bottle") || key.equals("item/minecraft:bucket")
					|| key.startsWith("item/minecraft:") && key.endsWith("_bucket"))
				events.add(new Event(OFFHAND, key, 1));
		}
		for (var level : List.of(BEGINNER, INTERMEDIATE)) {
			// A bare pot breaks immediately. Never allocate a clip to a sustained hit.
			var instant = new Event(BREAK_BLOCK, "block/minecraft:flower_pot", 1);
			var unused = learner.event(instant, level, vocabulary.render(instant, 0));
			assertFalse(script.containsKey(new Reading(unused.chinese(), level.speechRate)));
		}
		for (Event event : events) {
			assertTrue(vocabulary.supports(event), event::toString);
			for (int i = 0; i < vocabulary.variantCount(event); i++) {
				var original = vocabulary.render(event, i);
				for (var level : List.of(BEGINNER, INTERMEDIATE)) {
					var line = learner.event(event, level, original);
					assertEquals(line.pinyin(), script.get(new Reading(line.chinese(), level.speechRate)), line::chinese);
				}
			}
		}
	}

	@Test void revisedLinesFollowTheCurrentWordingForDropsContainersAndManualQueries() {
		var script = SerenaReadings.collect(library, vocabulary);
		for (var event : List.of(
				new Event(PICKUP, "item/minecraft:lily_of_the_valley", 1),
				new Event(STORE, "item/minecraft:blue_orchid", 1),
				new Event(PUT_HOPPER, "item/minecraft:poppy", 1),
				new Event(OFFHAND, "item/minecraft:poppy", 1),
				new Event(TAKE_OUT, "item/minecraft:pink_petals", 1))) {
			for (int i = 0; i < vocabulary.variantCount(event); i++) {
				var line = learner.event(event, INTERMEDIATE, vocabulary.render(event, i));
				assertEquals(line.pinyin(), script.get(new Reading(line.chinese(), INTERMEDIATE.speechRate)), line::chinese);
			}
		}
		var ore = new Event(PICKUP, "item/minecraft:deepslate_lapis_ore", 1);
		var simple = learner.event(ore, BEGINNER, vocabulary.render(ore, 0));
		assertEquals(simple.pinyin(), script.get(new Reading(simple.chinese(), BEGINNER.speechRate)));
		var word = vocabulary.lookup(new Event(LOOK, "item/minecraft:lilac", 1));
		assertFalse(script.containsKey(new Reading(word.chinese(), SystemVoices.NORMAL_RATE)));
		for (int n : List.of(1, 10, 64, 100)) {
			var count = new Event(HAVE, "item/minecraft:dandelion", n);
			for (int i = 0; i < vocabulary.variantCount(count); i++) {
				var answer = vocabulary.render(count, i);
				assertFalse(script.containsKey(new Reading(answer.chinese(), SystemVoices.NORMAL_RATE)), answer::chinese);
			}
		}
	}

	@Test void lookingUpTheSameWordKeepsTheReviewedLearningPronunciation() {
		int matches = 0;
		for (String key : vocabulary.keys()) {
			var target = new Event(LOOK, key, 1);
			if (!vocabulary.supports(target)) continue;
			var word = vocabulary.lookup(target);
			var term = LearnerNarration.term(word.chinese());
			if (term == null) continue;
			assertEquals(term.pinyin(), word.pinyin(), () -> key + " " + word.chinese());
			matches++;
		}
		assertTrue(matches > 1000, "Expected shared vocabulary across item, block and entity queries");
		var kelp = vocabulary.lookup(new Event(LOOK, "item/minecraft:dried_kelp", 1));
		assertEquals(List.of("gān", "hǎi", "dài"), kelp.pinyin());
		var cutter = vocabulary.lookup(new Event(LOOK, "block/minecraft:stonecutter", 1));
		assertEquals(List.of("qiē", "shí", "jī"), cutter.pinyin());
	}

	@Test void everyMinuteMapsToARecordedPeriodAtBothLearningSpeeds() {
		var script = ReleaseReadings.collect(library, vocabulary);
		script.putAll(SerenaReadings.collect(library, vocabulary));
		var periods = new HashSet<Action>();
		for (int minute = 0; minute < 1440; minute++) {
			var period = new Environment(minute, null, null, null).period();
			if (!periods.add(period)) continue;
			for (var level : List.of(BEGINNER, INTERMEDIATE)) {
				for (var original : library.actions().get(period)) {
					var line = learner.core(original, null, level);
					assertFalse(line.chinese().contains("点"), line::chinese);
					assertEquals(line.pinyin(), script.get(new Reading(line.chinese(), level.speechRate)), line::chinese);
				}
			}
		}
		assertEquals(Set.of(TIME_EARLY, TIME_MORNING, TIME_FORENOON, TIME_NOON,
				TIME_AFTERNOON, TIME_EVENING, TIME_NIGHT), periods);
	}

	@Test void everyBundledReadingIsASentenceAndExactClockReadingsAreRetired() {
		var script = ReleaseReadings.collect(library, vocabulary);
		script.putAll(SerenaReadings.collect(library, vocabulary));
		for (var reading : script.keySet()) {
			assertTrue(reading.chinese().endsWith("。"), reading::toString);
			assertFalse(reading.chinese().startsWith("现在是") && reading.chinese().contains("点"), reading::toString);
		}
	}

	@Test void inventoryAndCrosshairQueriesRemainAvailableWithoutBundledRecordings() {
		var script = ReleaseReadings.collect(library, vocabulary);
		script.putAll(SerenaReadings.collect(library, vocabulary));
		for (var event : List.of(
				new Event(HOLD, "item/minecraft:iron_pickaxe", 1),
				new Event(HOLD, "item/minecraft:oak_planks", 2),
				new Event(HOLD, "item/minecraft:potion", 1, true),
				new Event(HAVE, "item/minecraft:wooden_sword", 10),
				new Event(HAVE, "item/minecraft:coal", 64),
				new Event(HAVE, "item/minecraft:oak_planks", 100),
				new Event(LOOK, "block/minecraft:iron_ore", 1),
				new Event(LOOK, "entity/minecraft:sheep", 1))) {
			for (int i = 0; i < vocabulary.variantCount(event); i++) {
				var line = vocabulary.render(event, i);
				assertTrue(line.action().onDemandSpeech());
				assertEquals(line.characters().size(), line.pinyin().size());
				for (int rate : List.of(BEGINNER.speechRate, INTERMEDIATE.speechRate, SystemVoices.NORMAL_RATE))
					assertFalse(script.containsKey(new Reading(line.chinese(), rate)), line::chinese);
			}
		}
		var tab = vocabulary.lookup(new Event(LOOK, "item/minecraft:splash_potion", 1, true));
		assertFalse(script.containsKey(new Reading(tab.chinese(), SystemVoices.NORMAL_RATE)));
	}

	@Test void recordPlausibleInputsEvenWhenTheTemplateSupportsImpossibleOnes() {
		var script = ReleaseReadings.collect(library, vocabulary);
		script.putAll(SerenaReadings.collect(library, vocabulary));
		for (var level : List.of(BEGINNER, INTERMEDIATE)) {
			for (var event : List.of(
					new Event(PICKUP, "item/minecraft:name_tag", 1),
					new Event(CRAFT, "item/minecraft:oak_door", 3),
					new Event(COLLECT_OUTPUT, "item/minecraft:iron_ingot", 1),
					new Event(TAKE_HOPPER, "item/minecraft:glass", 2))) {
				var answer = learner.event(event, level, vocabulary.render(event, 0));
				assertEquals(answer.pinyin(), script.get(new Reading(answer.chinese(), level.speechRate)), answer::chinese);
			}
			var egg = new Event(CRAFT, "item/minecraft:zombie_spawn_egg", 1);
			var impossible = learner.event(egg, level, vocabulary.render(egg, 0));
			assertFalse(script.containsKey(new Reading(impossible.chinese(), level.speechRate)));
		}
		var quantity = vocabulary.render(new Event(HAVE, "item/minecraft:wooden_sword", 100), 0);
		assertFalse(script.containsKey(new Reading(quantity.chinese(), SystemVoices.NORMAL_RATE)));
	}

	@Test @EnabledIfSystemProperty(named = "comprehensibleInput.testSerena", matches = "true")
	void entireScriptIsBundledWithOneDistinctSoundPerReading() throws Exception {
		var readings = ReleaseReadings.collect(library, vocabulary);
		SerenaReadings.collect(library, vocabulary).forEach((key, py) -> {
			var previous = readings.putIfAbsent(key, py);
			if (previous != null) assertEquals(previous, py);
		});
		var narrator = PackagedSpeech.PUBLIC_NARRATOR;
		assertEquals(Set.of(narrator), PackagedSpeech.voices());
		var assets = new HashSet<String>();
		for (var row : readings.keySet()) {
			var key = PackagedSpeech.recording(narrator, row.chinese(), row.rate());
			assertNotNull(key, row::toString);
			assertTrue(assets.add(key), row::toString);
			try (var audio = getClass().getResourceAsStream("/assets/comprehensible-input/sounds/" + key + ".ogg")) {
				assertNotNull(audio, row::toString);
				assertArrayEquals(new byte[]{'O', 'g', 'g', 'S'}, audio.readNBytes(4));
			}
		}
	}

	@Test @EnabledIfSystemProperty(named = "comprehensibleInput.testSerena", matches = "true")
	void oldQueriesCanUseLocalSpeechWithoutLosingTheirTextOrAnkiMedia() {
		var name = vocabulary.render(new Event(HOTBAR, "item/minecraft:iron_pickaxe", 1), 0);
		var tab = vocabulary.lookup(new Event(LOOK, "block/minecraft:crafting_table", 1));
		var clock = new Environment(840, null, null, null).clock();
		var oldLook = vocabulary.render(new Event(LOOK, "block/minecraft:oak_log", 1), 0);
		var held = vocabulary.render(new Event(HOLD, "item/minecraft:stick", 1), 1);
		var count = vocabulary.render(new Event(HAVE, "item/minecraft:apple", 3), 0);
		for (var line : List.of(name, tab, clock, oldLook, held, count)) {
			int rate = line == name ? INTERMEDIATE.speechRate : SystemVoices.NORMAL_RATE;
			var suffix = "pack_" + "a".repeat(32);
			var previous = new AnkiCard(line, PackagedSpeech.PUBLIC_NARRATOR, suffix, null, rate);
			var card = PackagedSpeech.forHistory(previous, BEGINNER);
			assertEquals(line, card.sentence());
			assertEquals(rate, card.rate());
			assertEquals("", card.voice());
			assertNull(card.suffix());
			assertEquals(suffix, previous.suffix());
			var exported = new AnkiCard(line, previous.voice(), suffix, new AnkiCard.Audio("saved.ogg", "AQ=="), rate);
			assertSame(exported, PackagedSpeech.forHistory(exported, BEGINNER));
		}
	}

	@Test @EnabledIfSystemProperty(named = "comprehensibleInput.testSerena", matches = "true")
	void silentHistoryKeepsItsRecordedSpeedAcrossLevelChanges() throws Exception {
		var event = new Event(COLLECT_OUTPUT, "item/minecraft:netherite_scrap", 1);
		var line = learner.event(event, BEGINNER, vocabulary.render(event, 0));
		assertEquals("我取出了下界合金碎片。", line.chinese());
		for (var recorded : List.of(BEGINNER, INTERMEDIATE)) {
			var silent = new AnkiCard(line, "", null, null, recorded.speechRate);
			var legacy = new AnkiCard(line, "", null, null);
			assertEquals(recorded.speechRate, PackagedSpeech.forHistory(legacy, recorded).rate());
			var asset = PackagedSpeech.recording(PackagedSpeech.PUBLIC_NARRATOR, line.chinese(), recorded.speechRate);
			assertNotNull(asset);
			for (var current : LearningLevel.values()) {
				var replay = PackagedSpeech.forHistory(silent, current);
				assertSame(line, replay.sentence());
				assertEquals(recorded.speechRate, replay.rate());
				assertEquals(asset, replay.suffix());
				assertNotNull(replay.withAudio(null).audio());
			}
			assertNull(silent.suffix());
		}
	}

	@Test void historyRateUsesLevelOnlyForLegacySilentCards() {
		var line = learner.examples(BEGINNER).getFirst();
		var old = new AnkiCard(line, "", null, null);
		var normal = new AnkiCard(line, "Test", null, null);
		var slow = new AnkiCard(line, "", null, null, BEGINNER.speechRate);
		assertEquals(INTERMEDIATE.speechRate, PackagedSpeech.historyRate(old, INTERMEDIATE));
		assertEquals(SystemVoices.NORMAL_RATE, PackagedSpeech.historyRate(normal, BEGINNER));
		assertEquals(BEGINNER.speechRate, PackagedSpeech.historyRate(slow, INTERMEDIATE));
	}

	@Test @EnabledIfSystemProperty(named = "comprehensibleInput.testSerena", matches = "true")
	void oldSilentHistoryCanReplayAndExportTheExactNewAudioWithoutChangingItsEntry() throws Exception {
		var flower = new Event(PICKUP, "item/minecraft:wildflowers", 1);
		var line = learner.event(flower, BEGINNER, vocabulary.render(flower, 0));
		var original = new AnkiCard(line, "", null, null);
		var replay = PackagedSpeech.forHistory(original, INTERMEDIATE);
		assertEquals("我捡到了小花。", replay.sentence().chinese());
		assertSame(line, replay.sentence());
		assertEquals(BEGINNER.speechRate, replay.rate());
		assertEquals("", original.voice());
		assertSame(replay, PackagedSpeech.forHistory(replay, ORIGINAL));
		var audio = replay.withAudio(null).audio();
		try (var input = getClass().getResourceAsStream("/assets/comprehensible-input/sounds/" + replay.suffix() + ".ogg")) {
			assertNotNull(input);
			assertArrayEquals(input.readAllBytes(), Base64.getDecoder().decode(audio.base64()));
		}
		var unknown = new AnkiCard(new Sentence("missing", "云", List.of("yún"), "cloud", HOTBAR), "", null, null);
		assertSame(unknown, PackagedSpeech.forHistory(unknown, BEGINNER));
	}
}
