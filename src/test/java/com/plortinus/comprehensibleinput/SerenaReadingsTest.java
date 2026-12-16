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
			for (var action : List.of(BOARD_BOAT, LEAVE_BOAT, MOUNT_HORSE, DISMOUNT_HORSE, MOUNT_CAMEL, DISMOUNT_CAMEL)) {
				var line = LearnerNarration.vehicleChange(action);
				assertEquals(line.pinyin(), script.get(new Reading(line.chinese(), level.speechRate)));
				assertEquals(line, learner.describe(new LearnerNarration.Observation(line, null), level));
			}
			var rowing = learner.movement(ROW_BOAT, level);
			assertEquals("huá", rowing.pinyin().get(rowing.pinyin().size() - 2));
			assertEquals(rowing.pinyin(), script.get(new Reading(rowing.chinese(), level.speechRate)));
		}
	}

	@Test void retiredPhrasingsRetainTheirOldReadingsForHistoryOnly() {
		var script = ReleaseReadings.collect(library, vocabulary);
		for (var line : List.of("我穿着护腿。", "我做了镐子。", "我在挖矿石。"))
			assertTrue(script.containsKey(new Reading(line, BEGINNER.speechRate)));
		assertTrue(script.containsKey(new Reading("我正在破坏工作台。", INTERMEDIATE.speechRate)));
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

	@Test void priorityReadingsFollowTheGameIncludingStacksAndAlternatePhrasings() {
		var script = SerenaReadings.collect(library, vocabulary);
		for (var level : List.of(BEGINNER, INTERMEDIATE)) {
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
				assertEquals(line.pinyin(), script.get(new Reading(line.chinese(), SystemVoices.NORMAL_RATE)));
			}
		}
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
	void oldSilentHistoryCanReplayAndExportTheExactNewAudioWithoutChangingItsEntry() throws Exception {
		var flower = new Event(PICKUP, "item/minecraft:wildflowers", 1);
		var line = learner.event(flower, BEGINNER, vocabulary.render(flower, 0));
		var original = new AnkiCard(line, "", null, null);
		var replay = PackagedSpeech.forHistory(original, INTERMEDIATE);
		assertEquals("我捡到了花丛。", replay.sentence().chinese());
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
